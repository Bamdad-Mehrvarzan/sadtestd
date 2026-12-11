/* Local calendar: ISO submission stays compatible with the appointment endpoint. */
document.addEventListener('DOMContentLoaded', () => {
    const pad = value => String(value).padStart(2, '0');
    const iso = date => `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
    const makeDate = (year, month, day) => new Date(year, month, day, 12);
    const fromISO = value => {
        const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value || '');
        if (!match) return null;
        const date = makeDate(+match[1], +match[2] - 1, +match[3]);
        return iso(date) === value ? date : null;
    };
    const fromText = value => {
        const match = /^(\d{1,2})\/(\d{1,2})\/(\d{4})$/.exec(value.trim());
        return match ? fromISO(`${match[3]}-${pad(+match[2])}-${pad(+match[1])}`) : null;
    };
    const display = date => `${pad(date.getDate())}/${pad(date.getMonth() + 1)}/${date.getFullYear()}`;
    const monthFormat = new Intl.DateTimeFormat('it-IT', {month:'long', year:'numeric'});
    const dayFormat = new Intl.DateTimeFormat('it-IT', {weekday:'long', day:'numeric', month:'long', year:'numeric'});

    document.querySelectorAll('[data-appointment-schedule]').forEach(root => {
        const value = root.querySelector('[data-schedule-value]');
        const day = root.querySelector('[data-schedule-day]');
        const hour = root.querySelector('[data-schedule-hour]');
        const minute = root.querySelector('[data-schedule-minute]');
        const toggle = root.querySelector('[data-calendar-toggle]');
        const calendar = root.querySelector('[data-calendar]');
        const title = root.querySelector('[data-calendar-month]');
        const grid = root.querySelector('[data-calendar-days]');
        const previous = root.querySelector('[data-calendar-previous]');
        const next = root.querySelector('[data-calendar-next]');
        const todayButton = root.querySelector('[data-calendar-today]');
        const providerDays = new Set((root.dataset.providerDays || '').split(',').filter(Boolean));
        const requesterDays = new Set((root.dataset.requesterDays || '').split(',').filter(Boolean));
        const weekdays = ['SUNDAY','MONDAY','TUESDAY','WEDNESDAY','THURSDAY','FRIDAY','SATURDAY'];
        const minimum = root.dataset.min || '';
        const today = fromISO(minimum.slice(0,10)) || makeDate(new Date().getFullYear(),new Date().getMonth(),new Date().getDate());
        let selected = null, view = makeDate(today.getFullYear(),today.getMonth(),1), buttons = [];
        [hour,minute].forEach((control,index) => {
            for (let number=0; number<(index === 0 ? 24 : 60); number++) {
                const option=document.createElement('option');option.value=pad(number);option.textContent=pad(number);control.appendChild(option);
            }
        });
        const initial = /^(\d{4}-\d{2}-\d{2})T(\d{2}):(\d{2})/.exec(value.value);
        if (initial && fromISO(initial[1])) {
            selected=fromISO(initial[1]);day.value=display(selected);hour.value=initial[2];minute.value=initial[3];
            view=makeDate(selected.getFullYear(),selected.getMonth(),1);
        }
        const sync = () => {
            selected=fromText(day.value);
            day.setCustomValidity(day.value && !selected ? 'Indica una data valida nel formato gg/mm/aaaa.'
                : selected && iso(selected)<iso(today) ? 'Scegli oggi o una data successiva.' : '');
            value.value=selected && hour.value && minute.value ? `${iso(selected)}T${hour.value}:${minute.value}` : '';
            minute.setCustomValidity(value.value && minimum && value.value<minimum ? 'Scegli un orario futuro.' : '');
        };
        const close = (restoreFocus=false) => {
            calendar.hidden=true;toggle.setAttribute('aria-expanded','false');
            if(restoreFocus)toggle.focus();
        };
        const select = date => {
            selected=date;day.value=display(date);sync();close();hour.focus();
        };
        const render = focusDate => {
            title.textContent=monthFormat.format(view);
            previous.disabled=makeDate(view.getFullYear(),view.getMonth(),1)<=makeDate(today.getFullYear(),today.getMonth(),1);
            grid.replaceChildren();buttons=[];
            const start=makeDate(view.getFullYear(),view.getMonth(),1);
            start.setDate(1-(start.getDay()+6)%7);
            for(let index=0;index<42;index++) {
                const date=makeDate(start.getFullYear(),start.getMonth(),start.getDate()+index);
                const button=document.createElement('button');button.type='button';button.textContent=date.getDate();
                button.dataset.date=iso(date);button.setAttribute('aria-label',dayFormat.format(date));
                button.className='appointment-calendar-day';
                if(date.getMonth()!==view.getMonth())button.classList.add('is-other-month');
                if(iso(date)===iso(today)){button.classList.add('is-today');button.setAttribute('aria-current','date');}
                if(selected && iso(date)===iso(selected)){button.classList.add('is-selected');button.setAttribute('aria-pressed','true');}
                button.disabled=iso(date)<iso(today);
                if (!button.disabled && providerDays.has(weekdays[date.getDay()])) {
                    const compatible = requesterDays.size === 0 || requesterDays.has(weekdays[date.getDay()]);
                    const explanation = compatible ? 'Giorno compatibile con le disponibilità indicate' : 'Disponibile solo per l’erogatore: da concordare con l’assistito';
                    button.classList.add(compatible ? 'is-compatible' : 'is-provider-available');
                    button.setAttribute('aria-label', `${dayFormat.format(date)} — ${explanation}`);
                    button.setAttribute('title', explanation);
                }
                button.addEventListener('click',()=>select(date));
                button.addEventListener('keydown',event=>{
                    const offsets={ArrowLeft:-1,ArrowRight:1,ArrowUp:-7,ArrowDown:7,Home:-(date.getDay()+6)%7,End:6-(date.getDay()+6)%7};
                    let destination;
                    if(Object.hasOwn(offsets,event.key))destination=makeDate(date.getFullYear(),date.getMonth(),date.getDate()+offsets[event.key]);
                    else if(event.key==='PageUp' || event.key==='PageDown')destination=makeDate(date.getFullYear(),date.getMonth()+(event.key==='PageUp'?-1:1),1);
                    if(!destination)return;
                    event.preventDefault();if(iso(destination)<iso(today))destination=today;
                    view=makeDate(destination.getFullYear(),destination.getMonth(),1);render(destination);
                });
                grid.appendChild(button);buttons.push(button);
            }
            if(focusDate)buttons.find(button=>button.dataset.date===iso(focusDate) && !button.disabled)?.focus();
        };
        toggle.addEventListener('click',()=>{
            if(!calendar.hidden){close(true);return;}
            const date=fromText(day.value);
            const focusDate=date && iso(date)>=iso(today)?date:today;
            view=makeDate(focusDate.getFullYear(),focusDate.getMonth(),1);
            calendar.hidden=false;toggle.setAttribute('aria-expanded','true');render(focusDate);
        });
        previous.addEventListener('click',()=>{view=makeDate(view.getFullYear(),view.getMonth()-1,1);render();});
        next.addEventListener('click',()=>{view=makeDate(view.getFullYear(),view.getMonth()+1,1);render();});
        todayButton.addEventListener('click',()=>select(today));
        calendar.addEventListener('keydown',event=>{if(event.key==='Escape'){event.preventDefault();event.stopPropagation();close(true);}});
        day.addEventListener('input',sync);
        day.addEventListener('change',()=>{sync();if(selected)day.value=display(selected);});
        hour.addEventListener('change',sync);minute.addEventListener('change',sync);
        root.closest('form').addEventListener('submit',sync);
        root.closest('.modal')?.addEventListener('hidden.bs.modal',()=>close());
        sync();
    });
});
