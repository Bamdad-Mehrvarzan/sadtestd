/* Refresh the badge while the authenticated page is visible. Read state changes use CSRF-protected forms. */
document.addEventListener('DOMContentLoaded', () => {
    const bell = document.querySelector('[data-notification-bell]');
    if (!bell) return;
    const badge = bell.querySelector('[data-notification-badge]');
    const initialCount = Number(bell.dataset.unreadCount) || 0;
    const refreshNotice = document.querySelector('[data-notification-refresh]');
    let pending = false;
    const refresh = async () => {
        if (document.hidden || pending) return;
        pending = true;
        try {
            const response = await fetch(bell.dataset.countUrl, { credentials: 'same-origin', cache: 'no-store', headers: { Accept: 'application/json' } });
            if (!response.ok || response.redirected || !response.headers.get('content-type')?.includes('application/json')) return;
            const { unreadCount } = await response.json();
            if (!Number.isSafeInteger(unreadCount) || unreadCount < 0) return;
            bell.classList.toggle('has-unread', unreadCount > 0);
            bell.dataset.unreadCount = String(unreadCount);
            bell.setAttribute('aria-label', unreadCount ? `Notifiche: ${unreadCount} da leggere` : 'Notifiche: nessuna da leggere');
            badge.hidden = unreadCount === 0;
            badge.textContent = unreadCount > 99 ? '99+' : String(unreadCount);
            if (refreshNotice) refreshNotice.hidden = unreadCount <= initialCount;
        } catch { /* Keep the last known count when offline. */ }
        finally { pending = false; }
    };

    const sentList = document.querySelector('[data-sent-notifications]');
    let receiptsPending = false;
    const refreshReceipts = async () => {
        if (!sentList || document.hidden || receiptsPending) return;
        const rows = [...sentList.querySelectorAll('[data-read-receipt]')];
        if (!rows.length) return;
        receiptsPending = true;
        try {
            const url = new URL(sentList.dataset.receiptsUrl, window.location.href);
            url.searchParams.set('ids', rows.map(row => row.dataset.notificationId).join(','));
            const response = await fetch(url, { credentials: 'same-origin', cache: 'no-store', headers: { Accept: 'application/json' } });
            if (!response.ok || response.redirected || !response.headers.get('content-type')?.includes('application/json')) return;
            const { statuses } = await response.json();
            if (!Array.isArray(statuses)) return;
            statuses.forEach(status => {
                const row = rows.find(item => item.dataset.notificationId === String(status.id));
                if (!row || typeof status.read !== 'boolean') return;
                const fingerprint = JSON.stringify(status);
                if (row.dataset.receiptFingerprint === fingerprint) return;
                row.dataset.receiptFingerprint = fingerprint;
                row.classList.toggle('is-read', status.read);
                row.classList.toggle('is-pending', !status.read);
                row.querySelector('[data-receipt-check]').hidden = !status.read;
                row.querySelector('[data-receipt-label]').textContent = status.read ? 'Letta' : 'In attesa di lettura';
                row.querySelector('[data-receipt-details]').textContent = status.read
                    ? `Confermata da ${status.readBy} · ${status.readAtLabel}${status.readerCount > 1 ? ' · ' + status.readerCount + ' account' : ''}` : '';
            });
        } catch { /* Retain confirmed receipts when disconnected. */ }
        finally { receiptsPending = false; }
    };
    window.setInterval(refresh, 30000);
    if (sentList) window.setInterval(refreshReceipts, 30000);
    document.addEventListener('visibilitychange', () => { if (!document.hidden) { refresh(); refreshReceipts(); } });
});
