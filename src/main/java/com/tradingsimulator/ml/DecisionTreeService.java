package com.tradingsimulator.ml;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tradingsimulator.config.SimulatorProperties;
import com.tradingsimulator.dto.IndicatorDtos.IndicatorPointDto;
import com.tradingsimulator.dto.MlDtos.*;
import com.tradingsimulator.entity.*;
import com.tradingsimulator.exception.BusinessValidationException;
import com.tradingsimulator.exception.ResourceNotFoundException;
import com.tradingsimulator.indicator.TechnicalIndicatorService;
import com.tradingsimulator.repository.ModelEvaluationRepository;
import com.tradingsimulator.repository.TradingModelRepository;
import com.tradingsimulator.stock.StockDataService;
import com.tradingsimulator.util.MoneyUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import weka.classifiers.Evaluation;
import weka.classifiers.trees.J48;
import weka.core.Attribute;
import weka.core.DenseInstance;
import weka.core.Instance;
import weka.core.Instances;

import java.io.*;
import java.time.LocalDate;
import java.util.*;

@Service
public class DecisionTreeService {

    private static final Logger log = LoggerFactory.getLogger(DecisionTreeService.class);
    private static final List<String> CLASS_LABELS = List.of("UP", "DOWN", "FLAT");
    public static final int MIN_USABLE_RECORDS = 40;
    public static final int MIN_TRAIN_RECORDS = 25;
    public static final int MIN_TEST_RECORDS = 10;

    private final StockDataService stockDataService;
    private final TechnicalIndicatorService indicatorService;
    private final TradingModelRepository modelRepo;
    private final ModelEvaluationRepository evaluationRepo;
    private final SimulatorProperties props;
    private final ObjectMapper objectMapper;

    public DecisionTreeService(StockDataService stockDataService,
                               TechnicalIndicatorService indicatorService,
                               TradingModelRepository modelRepo,
                               ModelEvaluationRepository evaluationRepo,
                               SimulatorProperties props,
                               ObjectMapper objectMapper) {
        this.stockDataService = stockDataService;
        this.indicatorService = indicatorService;
        this.modelRepo = modelRepo;
        this.evaluationRepo = evaluationRepo;
        this.props = props;
        this.objectMapper = objectMapper;
    }

    /**
     * Represents one feature row strictly computed from information on or before `date`.
     * The target `actualDirection` uses the subsequent trading day's return ONLY for training/evaluation labels.
     */
    public record FeatureRow(
            LocalDate date,
            double closePrice,
            double shortSmaRatio,
            double longSmaRatio,
            double smaDiffRatio,
            double dailyReturnPct,
            double momentum5Pct,
            double momentum10Pct,
            double rsi14,
            double volumeRatio,
            boolean hasVolumeFeature,
            Double nextReturnPct,
            PriceDirection actualDirection
    ) {}

    public record SplitDataset(
            List<FeatureRow> trainRows,
            List<FeatureRow> testRows,
            List<FeatureRow> allUsableRows,
            boolean includeVolume,
            int purgeGapRows
    ) {}

    public record PredictionOutput(
            PriceDirection direction,
            double confidence
    ) {}

    /**
     * Builds strictly causal features and chronological 70/30 split with a 1-bar purge gap
     * so no training row's target label depends on any price inside the test period.
     */
    public SplitDataset buildChronologicalSplit(List<IndicatorPointDto> points,
                                                double returnThresholdPct,
                                                double trainRatio) {
        List<FeatureRow> usable = new ArrayList<>();
        int n = points.size();
        // Exclude last row (no next-day target) and rows missing required indicator history
        for (int i = 0; i < n - 1; i++) {
            IndicatorPointDto curr = points.get(i);
            IndicatorPointDto next = points.get(i + 1);

            if (curr.shortSma() == null || curr.longSma() == null || curr.smaDifference() == null
                    || curr.dailyReturnPercent() == null || curr.momentum5Percent() == null
                    || curr.momentum10Percent() == null || curr.rsi14() == null) {
                continue;
            }
            double currClose = curr.analysisPrice().doubleValue();
            double nextClose = next.analysisPrice().doubleValue();
            if (currClose <= 0 || nextClose <= 0) continue;

            double nextRetPct = ((nextClose - currClose) / currClose) * 100.0;
            PriceDirection label;
            if (nextRetPct > returnThresholdPct) {
                label = PriceDirection.UP;
            } else if (nextRetPct < -returnThresholdPct) {
                label = PriceDirection.DOWN;
            } else {
                label = PriceDirection.FLAT;
            }

            // Normalized scale-invariant ratios so tree splits generalize well across price levels
            double shortRatio = ((currClose / curr.shortSma().doubleValue()) - 1.0) * 100.0;
            double longRatio = ((currClose / curr.longSma().doubleValue()) - 1.0) * 100.0;
            double smaDiffRatio = (curr.smaDifference().doubleValue() / curr.longSma().doubleValue()) * 100.0;

            boolean hasVol = curr.volumeRatio() != null;
            double volRatio = hasVol ? curr.volumeRatio() : 1.0;

            usable.add(new FeatureRow(
                    curr.date(),
                    currClose,
                    shortRatio,
                    longRatio,
                    smaDiffRatio,
                    curr.dailyReturnPercent(),
                    curr.momentum5Percent(),
                    curr.momentum10Percent(),
                    curr.rsi14(),
                    volRatio,
                    hasVol,
                    MoneyUtil.round4(nextRetPct),
                    label
            ));
        }

        if (usable.size() < MIN_USABLE_RECORDS) {
            return new SplitDataset(List.of(), List.of(), usable, false, 0);
        }

        long volPresentCount = usable.stream().filter(FeatureRow::hasVolumeFeature).count();
        boolean includeVolume = volPresentCount >= (usable.size() * 0.8);

        int splitIdx = (int) Math.floor(usable.size() * trainRatio);
        // 1-bar purge gap prevents boundary label leakage:
        // train rows end at splitIdx - 2, whose label references index splitIdx - 1 (< testStartDate at splitIdx).
        int trainEndExclusive = Math.max(0, splitIdx - 1);
        int purgeGap = splitIdx - trainEndExclusive;

        List<FeatureRow> trainRows = new ArrayList<>(usable.subList(0, trainEndExclusive));
        List<FeatureRow> testRows = new ArrayList<>(usable.subList(splitIdx, usable.size()));
        return new SplitDataset(trainRows, testRows, usable, includeVolume, purgeGap);
    }

    @Transactional
    public ModelStatusDto trainAndEvaluate(Long stockId, TrainModelRequest request) {
        StockInstrument stock = stockDataService.requireStock(stockId);

        int shortP = request != null && request.shortSmaPeriod() != null
                ? request.shortSmaPeriod() : props.getDefaultShortSma();
        int longP = request != null && request.longSmaPeriod() != null
                ? request.longSmaPeriod() : props.getDefaultLongSma();
        double threshold = request != null && request.returnThresholdPercent() != null
                ? request.returnThresholdPercent() : props.getDefaultReturnThresholdPercent();
        double trainRatio = request != null && request.trainRatio() != null
                ? request.trainRatio() : props.getDefaultTrainRatio();
        double confidenceFactor = request != null && request.confidenceFactor() != null
                ? request.confidenceFactor() : 0.25;
        int minNumObj = request != null && request.minNumObj() != null
                ? request.minNumObj() : 3;

        indicatorService.validatePeriods(shortP, longP);
        if (threshold < 0.01 || threshold > 10.0) {
            throw new BusinessValidationException("Return threshold must be between 0.01% and 10.0%.");
        }
        if (trainRatio < 0.50 || trainRatio > 0.85) {
            throw new BusinessValidationException("Train ratio must be between 0.50 and 0.85.");
        }
        if (confidenceFactor < 0.05 || confidenceFactor > 0.50) {
            throw new BusinessValidationException("J48 confidence factor must be between 0.05 and 0.50.");
        }
        if (minNumObj < 1 || minNumObj > 25) {
            throw new BusinessValidationException("J48 minNumObj must be between 1 and 25.");
        }

        List<StockPrice> prices = stockDataService.fetchPriceEntities(stockId, null, null);
        List<IndicatorPointDto> indicators = indicatorService.computeIndicators(prices, shortP, longP);
        SplitDataset split = buildChronologicalSplit(indicators, threshold, trainRatio);

        TradingModel modelEntity = new TradingModel();
        modelEntity.setStock(stock);
        modelEntity.setAlgorithm("J48");
        modelEntity.setShortSmaPeriod(shortP);
        modelEntity.setLongSmaPeriod(longP);
        modelEntity.setReturnThresholdPercent(threshold);
        modelEntity.setTrainRatio(trainRatio);
        modelEntity.setConfidenceFactor(confidenceFactor);
        modelEntity.setMinNumObj(minNumObj);
        modelEntity.setTotalUsableCount(split.allUsableRows().size());
        modelEntity.setTrainingCount(split.trainRows().size());
        modelEntity.setTestingCount(split.testRows().size());

        String featuresUsed = split.includeVolume()
                ? "shortSmaRatio, longSmaRatio, smaDiffRatio, dailyReturnPct, momentum5Pct, momentum10Pct, rsi14, volumeRatio"
                : "shortSmaRatio, longSmaRatio, smaDiffRatio, dailyReturnPct, momentum5Pct, momentum10Pct, rsi14";
        modelEntity.setFeaturesUsed(featuresUsed);

        if (split.trainRows().size() < MIN_TRAIN_RECORDS || split.testRows().size() < MIN_TEST_RECORDS) {
            modelEntity.setStatus(ModelStatus.INSUFFICIENT_DATA);
            modelEntity.setNotes("Insufficient historical data for reliable chronological J48 training. "
                    + "Usable rows: " + split.allUsableRows().size()
                    + " (need ≥ " + MIN_USABLE_RECORDS + "; train=" + split.trainRows().size()
                    + ", test=" + split.testRows().size() + "). Import more historical CSV rows or reduce Long SMA period.");
            modelEntity = modelRepo.save(modelEntity);
            return toStatusDto(modelEntity, null);
        }

        modelEntity.setTrainStartDate(split.trainRows().get(0).date());
        modelEntity.setTrainEndDate(split.trainRows().get(split.trainRows().size() - 1).date());
        modelEntity.setTestStartDate(split.testRows().get(0).date());
        modelEntity.setTestEndDate(split.testRows().get(split.testRows().size() - 1).date());

        try {
            ArrayList<Attribute> attrs = createAttributes(split.includeVolume());
            Instances trainSet = buildInstances("train_" + stock.getSymbol(), attrs, split.trainRows(), split.includeVolume());
            Instances testSet = buildInstances("test_" + stock.getSymbol(), attrs, split.testRows(), split.includeVolume());

            J48 j48 = new J48();
            j48.setConfidenceFactor((float) confidenceFactor);
            j48.setMinNumObj(minNumObj);
            j48.setUnpruned(false);
            j48.setReducedErrorPruning(false);
            j48.buildClassifier(trainSet);

            // Evaluate strictly out-of-sample on the later chronological test set
            Evaluation eval = new Evaluation(trainSet);
            eval.evaluateModel(j48, testSet);

            int[][] matrix = new int[CLASS_LABELS.size()][CLASS_LABELS.size()];
            double[][] rawMatrix = eval.confusionMatrix();
            for (int r = 0; r < CLASS_LABELS.size(); r++) {
                for (int c = 0; c < CLASS_LABELS.size(); c++) {
                    matrix[r][c] = (int) Math.round(rawMatrix[r][c]);
                }
            }

            List<PredictionRowDto> predictions = new ArrayList<>(split.testRows().size());
            for (int i = 0; i < split.testRows().size(); i++) {
                FeatureRow fr = split.testRows().get(i);
                Instance inst = testSet.instance(i);
                double[] dist = j48.distributionForInstance(inst);
                int bestIdx = argMax(dist);
                String predLabel = CLASS_LABELS.get(bestIdx);
                double confidence = MoneyUtil.round4(dist[bestIdx]);
                String actualLabel = fr.actualDirection().name();
                predictions.add(new PredictionRowDto(
                        fr.date(),
                        MoneyUtil.round2(fr.closePrice()),
                        fr.nextReturnPct() != null ? MoneyUtil.round2(fr.nextReturnPct()) : 0.0,
                        actualLabel,
                        predLabel,
                        confidence,
                        actualLabel.equals(predLabel)
                ));
            }

            modelEntity.setStatus(ModelStatus.TRAINED);
            modelEntity.setTreeText(j48.toString());
            modelEntity.setTreeNodes((int) Math.round(j48.measureTreeSize()));
            modelEntity.setTreeLeaves((int) Math.round(j48.measureNumLeaves()));
            modelEntity.setSerializedModel(serializeModel(j48));
            modelEntity.setNotes(String.format(
                    "Trained Weka J48 Decision Tree on %d chronological rows (%s to %s), purged %d boundary row(s) to eliminate label leakage, evaluated out-of-sample on %d later rows (%s to %s). Return threshold: ±%.2f%%.",
                    split.trainRows().size(),
                    modelEntity.getTrainStartDate(),
                    modelEntity.getTrainEndDate(),
                    split.purgeGapRows(),
                    split.testRows().size(),
                    modelEntity.getTestStartDate(),
                    modelEntity.getTestEndDate(),
                    threshold
            ));
            modelEntity = modelRepo.save(modelEntity);

            double accuracy = Double.isNaN(eval.pctCorrect()) ? 0.0 : eval.pctCorrect() / 100.0;
            double precisionW = sanitizeMetric(eval.weightedPrecision());
            double recallW = sanitizeMetric(eval.weightedRecall());
            double f1W = sanitizeMetric(eval.weightedFMeasure());

            ModelEvaluation evalEntity = new ModelEvaluation();
            evalEntity.setModel(modelEntity);
            evalEntity.setAccuracy(MoneyUtil.round4(accuracy));
            evalEntity.setPrecisionWeighted(MoneyUtil.round4(precisionW));
            evalEntity.setRecallWeighted(MoneyUtil.round4(recallW));
            evalEntity.setF1Weighted(MoneyUtil.round4(f1W));
            evalEntity.setCorrectlyClassified((int) Math.round(eval.correct()));
            evalEntity.setIncorrectlyClassified((int) Math.round(eval.incorrect()));
            evalEntity.setTotalEvaluated((int) eval.numInstances());
            evalEntity.setClassLabelsJson(objectMapper.writeValueAsString(CLASS_LABELS));
            evalEntity.setConfusionMatrixJson(objectMapper.writeValueAsString(matrix));
            evalEntity.setPredictionsJson(objectMapper.writeValueAsString(predictions));
            evalEntity.setEvaluationSummary(eval.toSummaryString("\n=== Weka J48 Out-of-Sample Evaluation ===\n", false)
                    + "\n" + eval.toMatrixString("=== Confusion Matrix ==="));
            evaluationRepo.save(evalEntity);

            log.info("Trained J48 model id={} for {} (train={}, test={}, acc={}%)",
                    modelEntity.getId(), stock.getSymbol(), split.trainRows().size(),
                    split.testRows().size(), MoneyUtil.round2(accuracy * 100.0));

            return toStatusDto(modelEntity, evalEntity.getAccuracy());
        } catch (Exception ex) {
            log.error("Weka J48 training failed for stock {}", stock.getSymbol(), ex);
            modelEntity.setStatus(ModelStatus.FAILED);
            modelEntity.setNotes("Weka J48 training failed: " + ex.getMessage());
            modelRepo.save(modelEntity);
            throw new BusinessValidationException("Decision Tree training failed: " + ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public ModelStatusDto getLatestModelStatus(Long stockId) {
        stockDataService.requireStock(stockId);
        Optional<TradingModel> opt = modelRepo.findTopByStockIdOrderByTrainedAtDescIdDesc(stockId);
        if (opt.isEmpty()) {
            return null;
        }
        TradingModel m = opt.get();
        Double acc = evaluationRepo.findByModelId(m.getId()).map(ModelEvaluation::getAccuracy).orElse(null);
        return toStatusDto(m, acc);
    }

    @Transactional(readOnly = true)
    public Optional<TradingModel> findLatestTrainedModel(Long stockId) {
        return modelRepo.findByStockIdOrderByTrainedAtDescIdDesc(stockId).stream()
                .filter(m -> m.getStatus() == ModelStatus.TRAINED && m.getSerializedModel() != null)
                .findFirst();
    }

    @Transactional(readOnly = true)
    public ModelEvaluationDto getLatestEvaluation(Long stockId) {
        stockDataService.requireStock(stockId);
        TradingModel model = modelRepo.findTopByStockIdOrderByTrainedAtDescIdDesc(stockId)
                .orElseThrow(() -> new ResourceNotFoundException("No Decision Tree model has been trained yet for this stock."));
        ModelEvaluation eval = evaluationRepo.findByModelId(model.getId())
                .orElseThrow(() -> new BusinessValidationException(
                        model.getStatus() == ModelStatus.INSUFFICIENT_DATA
                                ? model.getNotes()
                                : "No evaluation results available for the latest model."));
        try {
            List<String> labels = objectMapper.readValue(eval.getClassLabelsJson(), new TypeReference<>() {});
            int[][] matrix = objectMapper.readValue(eval.getConfusionMatrixJson(), int[][].class);
            return new ModelEvaluationDto(
                    model.getId(),
                    stockId,
                    model.getStock().getSymbol(),
                    model.getStatus(),
                    eval.getAccuracy(),
                    MoneyUtil.round2(eval.getAccuracy() * 100.0),
                    eval.getPrecisionWeighted(),
                    eval.getRecallWeighted(),
                    eval.getF1Weighted(),
                    eval.getCorrectlyClassified(),
                    eval.getIncorrectlyClassified(),
                    eval.getTotalEvaluated(),
                    labels,
                    matrix,
                    eval.getEvaluationSummary(),
                    eval.getEvaluatedAt()
            );
        } catch (Exception ex) {
            throw new BusinessValidationException("Unable to read stored model evaluation data.");
        }
    }

    @Transactional(readOnly = true)
    public ModelPredictionsDto getLatestPredictions(Long stockId) {
        stockDataService.requireStock(stockId);
        TradingModel model = modelRepo.findTopByStockIdOrderByTrainedAtDescIdDesc(stockId)
                .orElseThrow(() -> new ResourceNotFoundException("No Decision Tree model has been trained yet for this stock."));
        ModelEvaluation eval = evaluationRepo.findByModelId(model.getId())
                .orElseThrow(() -> new BusinessValidationException("No prediction results available yet for this stock."));
        try {
            List<PredictionRowDto> rows = objectMapper.readValue(eval.getPredictionsJson(), new TypeReference<>() {});
            return new ModelPredictionsDto(
                    model.getId(),
                    stockId,
                    model.getStock().getSymbol(),
                    model.getStatus(),
                    model.getTestStartDate(),
                    model.getTestEndDate(),
                    rows
            );
        } catch (Exception ex) {
            throw new BusinessValidationException("Unable to read stored model predictions.");
        }
    }

    /**
     * Predicts UP / DOWN / FLAT for every indicator point using the serialized trained J48 model.
     * Points on or after `model.testStartDate` are strictly out-of-sample.
     */
    public Map<LocalDate, PredictionOutput> predictForSeries(TradingModel model, List<IndicatorPointDto> indicators) {
        Map<LocalDate, PredictionOutput> map = new HashMap<>();
        if (model == null || model.getStatus() != ModelStatus.TRAINED || model.getSerializedModel() == null) {
            return map;
        }
        boolean includeVolume = model.getFeaturesUsed() != null && model.getFeaturesUsed().contains("volumeRatio");
        try {
            J48 j48 = deserializeModel(model.getSerializedModel());
            ArrayList<Attribute> attrs = createAttributes(includeVolume);
            Instances header = new Instances("predict_header", attrs, 0);
            header.setClassIndex(attrs.size() - 1);

            for (IndicatorPointDto p : indicators) {
                if (p.shortSma() == null || p.longSma() == null || p.smaDifference() == null
                        || p.dailyReturnPercent() == null || p.momentum5Percent() == null
                        || p.momentum10Percent() == null || p.rsi14() == null) {
                    continue;
                }
                double close = p.analysisPrice().doubleValue();
                if (close <= 0) continue;

                double shortRatio = ((close / p.shortSma().doubleValue()) - 1.0) * 100.0;
                double longRatio = ((close / p.longSma().doubleValue()) - 1.0) * 100.0;
                double smaDiffRatio = (p.smaDifference().doubleValue() / p.longSma().doubleValue()) * 100.0;
                double volRatio = p.volumeRatio() != null ? p.volumeRatio() : 1.0;

                Instance inst = createInstance(header, shortRatio, longRatio, smaDiffRatio,
                        p.dailyReturnPercent(), p.momentum5Percent(), p.momentum10Percent(),
                        p.rsi14(), volRatio, includeVolume, null);

                double[] dist = j48.distributionForInstance(inst);
                int bestIdx = argMax(dist);
                PriceDirection dir = PriceDirection.valueOf(CLASS_LABELS.get(bestIdx));
                map.put(p.date(), new PredictionOutput(dir, MoneyUtil.round4(dist[bestIdx])));
            }
        } catch (Exception ex) {
            log.warn("Could not generate J48 predictions from model id={}: {}", model.getId(), ex.getMessage());
        }
        return map;
    }

    private ArrayList<Attribute> createAttributes(boolean includeVolume) {
        ArrayList<Attribute> attrs = new ArrayList<>();
        attrs.add(new Attribute("shortSmaRatio"));
        attrs.add(new Attribute("longSmaRatio"));
        attrs.add(new Attribute("smaDiffRatio"));
        attrs.add(new Attribute("dailyReturnPct"));
        attrs.add(new Attribute("momentum5Pct"));
        attrs.add(new Attribute("momentum10Pct"));
        attrs.add(new Attribute("rsi14"));
        if (includeVolume) {
            attrs.add(new Attribute("volumeRatio"));
        }
        attrs.add(new Attribute("direction", new ArrayList<>(CLASS_LABELS)));
        return attrs;
    }

    private Instances buildInstances(String name, ArrayList<Attribute> attrs, List<FeatureRow> rows, boolean includeVolume) {
        Instances data = new Instances(name, attrs, rows.size());
        data.setClassIndex(attrs.size() - 1);
        for (FeatureRow r : rows) {
            Instance inst = createInstance(data, r.shortSmaRatio(), r.longSmaRatio(), r.smaDiffRatio(),
                    r.dailyReturnPct(), r.momentum5Pct(), r.momentum10Pct(),
                    r.rsi14(), r.volumeRatio(), includeVolume, r.actualDirection().name());
            data.add(inst);
        }
        return data;
    }

    private Instance createInstance(Instances dataset,
                                    double shortSmaRatio,
                                    double longSmaRatio,
                                    double smaDiffRatio,
                                    double dailyRet,
                                    double mom5,
                                    double mom10,
                                    double rsi14,
                                    double volRatio,
                                    boolean includeVolume,
                                    String label) {
        int size = dataset.numAttributes();
        DenseInstance inst = new DenseInstance(size);
        inst.setDataset(dataset);
        int idx = 0;
        inst.setValue(idx++, shortSmaRatio);
        inst.setValue(idx++, longSmaRatio);
        inst.setValue(idx++, smaDiffRatio);
        inst.setValue(idx++, dailyRet);
        inst.setValue(idx++, mom5);
        inst.setValue(idx++, mom10);
        inst.setValue(idx++, rsi14);
        if (includeVolume) {
            inst.setValue(idx++, volRatio);
        }
        if (label != null) {
            inst.setValue(idx, label);
        } else {
            inst.setMissing(idx);
        }
        return inst;
    }

    private int argMax(double[] probs) {
        int best = 0;
        for (int i = 1; i < probs.length; i++) {
            if (probs[i] > probs[best]) best = i;
        }
        return best;
    }

    private double sanitizeMetric(double v) {
        return Double.isNaN(v) || Double.isInfinite(v) ? 0.0 : v;
    }

    private byte[] serializeModel(J48 model) throws IOException {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ObjectOutputStream oos = new ObjectOutputStream(baos)) {
            oos.writeObject(model);
            oos.flush();
            return baos.toByteArray();
        }
    }

    private J48 deserializeModel(byte[] bytes) throws IOException, ClassNotFoundException {
        try (ByteArrayInputStream bais = new ByteArrayInputStream(bytes);
             ObjectInputStream ois = new ObjectInputStream(bais)) {
            return (J48) ois.readObject();
        }
    }

    private ModelStatusDto toStatusDto(TradingModel m, Double accuracy) {
        return new ModelStatusDto(
                m.getId(),
                m.getStock().getId(),
                m.getStock().getSymbol(),
                m.getAlgorithm(),
                m.getStatus(),
                m.getShortSmaPeriod(),
                m.getLongSmaPeriod(),
                m.getReturnThresholdPercent(),
                m.getTrainRatio(),
                m.getTotalUsableCount(),
                m.getTrainingCount(),
                m.getTestingCount(),
                m.getTrainStartDate(),
                m.getTrainEndDate(),
                m.getTestStartDate(),
                m.getTestEndDate(),
                m.getTreeText(),
                m.getTreeNodes(),
                m.getTreeLeaves(),
                m.getConfidenceFactor(),
                m.getMinNumObj(),
                m.getFeaturesUsed(),
                m.getNotes(),
                m.getTrainedAt(),
                accuracy != null ? MoneyUtil.round2(accuracy * 100.0) : null
        );
    }
}
