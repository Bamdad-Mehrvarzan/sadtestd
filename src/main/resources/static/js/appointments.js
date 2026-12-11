/* Conditional fields for appointments and provider/measure defaults. */
document.addEventListener('DOMContentLoaded', () => {
    document.querySelectorAll('[data-appointment-fields]').forEach(group => {
        const modes = [...group.querySelectorAll('[data-appointment-mode]')];
        const feedback = group.querySelector('[data-appointment-mode-feedback]');
        const clearFeedback = () => { if (feedback) { feedback.hidden = true; feedback.textContent = ''; } };
        group.querySelectorAll('[data-unavailable-reason]').forEach(choice => {
            const explain = () => {
                if (!feedback) return;
                feedback.textContent = choice.dataset.unavailableReason;
                feedback.hidden = false;
            };
            choice.addEventListener('mouseenter', explain);
            choice.addEventListener('focus', explain);
            choice.addEventListener('click', event => { event.preventDefault(); explain(); });
            choice.addEventListener('keydown', event => {
                if (event.key === 'Enter' || event.key === ' ') { event.preventDefault(); explain(); }
                if (event.key === 'Escape') clearFeedback();
            });
        });
        const refresh = () => {
            group.querySelectorAll('[data-appointment-panel]').forEach(panel => {
                const active = modes.some(mode => mode.dataset.appointmentMode === panel.dataset.appointmentPanel && mode.checked && !mode.disabled);
                panel.hidden = !active;
                panel.querySelectorAll('input, textarea, select').forEach(field => {
                    field.disabled = !active;
                    field.required = active && field.hasAttribute('data-appointment-required');
                });
            });
        };
        modes.forEach(mode => mode.addEventListener('change', () => { clearFeedback(); refresh(); }));
        refresh();
    });
    document.querySelectorAll('.modal[data-reopen="true"]').forEach(modal => {
        if (window.bootstrap) bootstrap.Modal.getOrCreateInstance(modal).show();
    });
});
