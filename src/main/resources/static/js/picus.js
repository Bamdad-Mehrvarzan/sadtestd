/* Ricerca e paginazione locali: nessuna modifica ai dati del server. */
document.addEventListener('DOMContentLoaded', () => {
    const controllers = new Map();
    const normalize = value => value.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLocaleLowerCase('it');
    document.querySelectorAll('table[data-paginated]').forEach(table => {
        const rows = [...table.querySelectorAll('tbody [data-table-row]')];
        if (!rows.length) return;
        const search = document.querySelector(`[data-search-for="${table.id}"]`);
        const status = document.querySelector(`[data-status-for="${table.id}"]`);
        if (status) {
            const initialStatus = new URLSearchParams(window.location.search).get('status');
            if ([...status.options].some(option => option.value === initialStatus)) status.value = initialStatus;
        }
        const size = Number(table.dataset.pageSize) || 5;
        let page = 0;
        const empty = table.tBodies[0].insertRow();
        const emptyCell = empty.insertCell();
        emptyCell.colSpan = table.tHead.rows[0].cells.length;
        emptyCell.className = 'filter-empty';
        emptyCell.textContent = 'Nessun risultato. Prova un’altra ricerca o cambia il filtro.';
        empty.hidden = true;
        const footer = document.createElement('div');
        footer.className = 'table-pagination';
        const summary = document.createElement('span');
        summary.setAttribute('role', 'status');
        summary.setAttribute('aria-live', 'polite');
        const navigation = document.createElement('nav');
        navigation.setAttribute('aria-label', table.dataset.paginationLabel || (table.id === 'catalogTable' ? 'Pagine del catalogo' : 'Pagine delle richieste'));
        const previous = document.createElement('button');
        const next = document.createElement('button');
        const pageLabel = document.createElement('span');
        previous.type = next.type = 'button';
        previous.className = next.className = 'btn btn-outline-secondary btn-sm';
        previous.textContent = '← Precedente';
        next.textContent = 'Successiva →';
        navigation.append(previous, pageLabel, next);
        footer.append(summary, navigation);
        table.closest('.table-responsive').after(footer);
        function render() {
            const query = normalize(search?.value.trim() || '');
            const filtered = rows.filter(row => normalize(row.textContent).includes(query)
                && (!status?.value || (status.value === 'DA_RIASSEGNARE'
                    ? row.dataset.assignment === 'RIFIUTATO' && row.dataset.status === 'IN_PROGRAMMAZIONE'
                    : row.dataset.status === status.value)));
            const pages = Math.max(1, Math.ceil(filtered.length / size));
            page = Math.min(page, pages - 1);
            rows.forEach(row => { row.hidden = true; });
            filtered.slice(page * size, (page + 1) * size).forEach(row => { row.hidden = false; });
            empty.hidden = filtered.length !== 0;
            summary.textContent = filtered.length ? `${page * size + 1}–${Math.min((page + 1) * size, filtered.length)} di ${filtered.length}` : '0 risultati';
            pageLabel.textContent = `Pagina ${page + 1} di ${pages}`;
            previous.disabled = page === 0;
            next.disabled = page === pages - 1;
        }
        search?.addEventListener('input', () => { page = 0; render(); });
        status?.addEventListener('change', () => { page = 0; render(); });
        previous.addEventListener('click', () => { page--; render(); });
        next.addEventListener('click', () => { page++; render(); });
        controllers.set(table.id, { reset() { page = 0; if (search) search.value = ''; render(); } });
        render();
    });
    document.querySelectorAll('[data-request-status]').forEach(button => {
        button.addEventListener('click', () => {
            const status = document.getElementById('requestStatus');
            if (!status) return;
            status.value = button.dataset.requestStatus;
            controllers.get('requestTable')?.reset();
            status.dispatchEvent(new Event('change'));
            document.getElementById('richieste')?.scrollIntoView({ block: 'start' });
            status.focus({ preventScroll: true });
        });
    });
    document.querySelector('.overview-card[href="#richieste"]')?.addEventListener('click', () => {
        const status = document.getElementById('requestStatus');
        if (status) status.value = '';
        controllers.get('requestTable')?.reset();
    });
    // Etichette associate anche nei moduli esistenti dei dialoghi.
    document.querySelectorAll('.modal .mb-3').forEach((group, index) => {
        const label = group.querySelector('label');
        const control = group.querySelector('input:not([type="hidden"]), textarea, select');
        if (label && control) {
            if (!control.id) control.id = `dialog-field-${index}`;
            label.htmlFor = control.id;
        }
    });
});
