/* Local section navigation. Links remain usable as server-rendered pages without JavaScript. */
document.addEventListener('DOMContentLoaded', () => {
    const workspace = document.querySelector('[data-ticket-workspace]');
    if (!workspace) return;
    const panels = [...workspace.querySelectorAll('[data-ticket-panel]')];
    const menuLinks = [...workspace.querySelectorAll('.ticket-case-menu [data-ticket-link]')];
    function select(name, updateUrl, focusHeading) {
        const panel = panels.find(item => item.dataset.ticketPanel === name);
        if (!panel) return;
        panels.forEach(item => { item.hidden = item !== panel; });
        menuLinks.forEach(link => {
            if (link.dataset.ticketLink === name) link.setAttribute('aria-current', 'page');
            else link.removeAttribute('aria-current');
        });
        workspace.dataset.ticketPanel = name;
        document.dispatchEvent(new CustomEvent('ticket:panelshown', { detail: { name, panel } }));
        if (updateUrl) {
            const url = new URL(window.location.href);
            url.searchParams.set('panel', name);
            window.history.replaceState(null, '', url.pathname + url.search + url.hash);
        }
        if (focusHeading) {
            const heading = panel.querySelector('h2');
            if (heading) { heading.setAttribute('tabindex', '-1'); heading.focus({ preventScroll: true }); }
        }
    }
    workspace.addEventListener('click', event => {
        const editorLink = event.target.closest('[data-appointment-editor-link]');
        if (editorLink && !event.ctrlKey && !event.metaKey && !event.shiftKey && !event.altKey && event.button === 0) {
            event.preventDefault();
            select('appointment', true, false);
            workspace.querySelector('#appointment-editor')?.scrollIntoView({ behavior: 'smooth', block: 'start' });
            return;
        }
        const selectionLink = event.target.closest('[data-provider-selection-link]');
        if (selectionLink && !event.ctrlKey && !event.metaKey && !event.shiftKey && !event.altKey && event.button === 0) {
            event.preventDefault();
            select('assignment', true, false);
            workspace.querySelector('[data-provider-picker-inline]')?.scrollIntoView({ behavior: 'smooth', block: 'start' });
            return;
        }
        const link = event.target.closest('a[data-ticket-link]');
        if (!link || event.button !== 0 || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
        if (!panels.some(panel => panel.dataset.ticketPanel === link.dataset.ticketLink)) return;
        event.preventDefault();
        select(link.dataset.ticketLink, true, true);
    });
    window.addEventListener('popstate', () => select(new URL(window.location.href).searchParams.get('panel') || 'summary', false, false));
    select(workspace.dataset.ticketPanel, false, false);
});
