// Shared API client, formatting utilities, loading bar & toast notification manager
const API = (() => {
    let activeRequests = 0;

    function setLoading(isLoading) {
        const bar = document.getElementById('globalLoadingBar');
        if (!bar) return;
        bar.classList.toggle('active', isLoading);
    }

    async function request(url, options = {}) {
        activeRequests++;
        setLoading(true);
        try {
            const headers = Object.assign({}, options.headers || {});
            const isFormData = options.body instanceof FormData;
            if (!isFormData && options.body && !headers['Content-Type']) {
                headers['Content-Type'] = 'application/json';
            }

            const resp = await fetch(url, {
                ...options,
                headers
            });

            const contentType = resp.headers.get('content-type') || '';
            let payload = null;
            if (contentType.includes('application/json')) {
                payload = await resp.json();
            } else {
                payload = await resp.text();
            }

            if (!resp.ok) {
                const msg = (payload && typeof payload === 'object' && payload.message)
                    ? payload.message
                    : (typeof payload === 'string' && payload.trim() ? payload : `Request failed (HTTP ${resp.status})`);
                const err = new Error(msg);
                err.status = resp.status;
                err.payload = payload;
                throw err;
            }
            return payload;
        } finally {
            activeRequests = Math.max(0, activeRequests - 1);
            if (activeRequests === 0) {
                setLoading(false);
            }
        }
    }

    return {
        get: (url) => request(url, { method: 'GET' }),
        post: (url, body) => request(url, {
            method: 'POST',
            body: body instanceof FormData ? body : JSON.stringify(body ?? {})
        }),
        put: (url, body) => request(url, {
            method: 'PUT',
            body: JSON.stringify(body ?? {})
        }),
        del: (url) => request(url, { method: 'DELETE' }),
        buildQuery(params) {
            const qs = new URLSearchParams();
            Object.entries(params).forEach(([k, v]) => {
                if (v !== null && v !== undefined && String(v).trim() !== '') {
                    qs.append(k, String(v));
                }
            });
            const s = qs.toString();
            return s ? `?${s}` : '';
        }
    };
})();

const Fmt = {
    inr(val) {
        if (val === null || val === undefined || isNaN(Number(val))) return '₹0.00';
        const num = Number(val);
        return '₹' + num.toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
    },
    num(val, decimals = 2) {
        if (val === null || val === undefined || isNaN(Number(val))) return '—';
        return Number(val).toLocaleString('en-IN', {
            minimumFractionDigits: decimals,
            maximumFractionDigits: decimals
        });
    },
    pct(val, signed = false) {
        if (val === null || val === undefined || isNaN(Number(val))) return '—';
        const n = Number(val);
        const prefix = signed && n > 0 ? '+' : '';
        return `${prefix}${n.toFixed(2)}%`;
    },
    int(val) {
        if (val === null || val === undefined || isNaN(Number(val))) return '—';
        return Math.round(Number(val)).toLocaleString('en-IN');
    },
    pnlClass(val) {
        const n = Number(val || 0);
        if (n > 0) return 'text-profit';
        if (n < 0) return 'text-loss';
        return '';
    },
    escapeHtml(str) {
        if (str === null || str === undefined) return '';
        return String(str)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    },
    signalBadge(val) {
        const v = String(val || 'HOLD').toUpperCase();
        const cls = 'badge-' + v.toLowerCase();
        return `<span class="signal-badge ${cls}">${Fmt.escapeHtml(v.replace('_', ' '))}</span>`;
    },
    dateTime(val) {
        if (!val) return '—';
        return String(val).replace('T', ' ').substring(0, 19);
    }
};

function showToast(message, type = 'info', durationMs = 4500) {
    const container = document.getElementById('toastContainer');
    if (!container) return;
    const item = document.createElement('div');
    item.className = `toast-item ${type}`;
    const icon = type === 'success' ? '✓' : type === 'error' ? '!' : type === 'warning' ? '⚠' : 'i';
    item.innerHTML = `<strong style="flex-shrink:0;">${icon}</strong><div style="flex:1;">${Fmt.escapeHtml(message)}</div>`;
    container.appendChild(item);
    setTimeout(() => {
        item.style.opacity = '0';
        item.style.transition = 'opacity 0.25s ease';
        setTimeout(() => item.remove(), 260);
    }, durationMs);
}
