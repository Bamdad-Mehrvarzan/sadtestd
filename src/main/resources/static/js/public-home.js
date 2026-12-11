(() => {
  const rows = [...document.querySelectorAll('.public-office')];
  const listContainer = document.getElementById('public-office-list');
  const search = document.getElementById('public-search');
  const dropdown = document.getElementById('public-comuni-dropdown');
  const count = document.getElementById('public-count');
  const activeChip = document.getElementById('active-comune-chip');
  const activeComuneName = document.getElementById('active-comune-name');
  const clearComuneBtn = document.getElementById('clear-comune-btn');
  const mapEl = document.querySelector('.campania-map');
  const radiusBtns = [...document.querySelectorAll('.radius-pill')];

  // Inizializza l'elenco dei 550 comuni campani (disponibile sincrono da campania-comuni.js o fetch)
  let comuniList = window.CAMPANIA_COMUNI || [];
  if (!comuniList.length) {
    fetch('/geo/campania-comuni.json')
      .then(res => res.ok ? res.json() : [])
      .then(data => { comuniList = data; })
      .catch(() => {});
  }
  let activeComune = null;
  let activeRadius = 'all';

  const norm = s => (s || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLocaleLowerCase('it').trim();

  // Formula di Haversine per distanza in chilometri
  function distanceKm(lat1, lon1, lat2, lon2) {
    const toRad = deg => deg * (Math.PI / 180);
    const dLat = toRad(lat2 - lat1);
    const dLon = toRad(lon2 - lon1);
    const a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
              Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) *
              Math.sin(dLon / 2) * Math.sin(dLon / 2);
    const c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    return 6371.0088 * c;
  }

  function hideDropdown() {
    if (dropdown) {
      dropdown.hidden = true;
      search?.setAttribute('aria-expanded','false');
      dropdown.innerHTML = '';
    }
  }

  // Identificazione di un comune campano da input utente
  function findComune(val) {
    if (!val) return null;
    const q = norm(val);
    if (!q) return null;

    // 1. Corrispondenza esatta per nome (es. "rotondi")
    let found = comuniList.find(c => norm(c.n) === q);
    if (found) return found;

    // 2. Corrispondenza con sigla provincia (es. "rotondi (av)" o "rotondi av")
    found = comuniList.find(c => norm(`${c.n} (${c.p})`) === q || norm(`${c.n} ${c.p}`) === q);
    if (found) return found;

    // 3. Prefisso iniziale (se almeno 3 lettere)
    if (q.length >= 3) {
      found = comuniList.find(c => norm(c.n).startsWith(q));
      if (found) return found;
    }

    // 4. Inclusione (se almeno 4 lettere)
    if (q.length >= 4) {
      found = comuniList.find(c => q.includes(norm(c.n)) || norm(c.n).includes(q));
      if (found) return found;
    }

    return null;
  }

  function render() {
    if (!search || !count) return;
    radiusBtns.forEach(btn=>{btn.disabled=btn.dataset.radius!=='all'&&!activeComune;btn.setAttribute('aria-pressed',String(btn.dataset.radius===activeRadius));btn.title=btn.disabled?'Seleziona prima un comune o usa la tua posizione':'';});
    const rawVal = search.value.trim();
    const query = norm(rawVal);
    const originLabel=activeComune ? activeComune.n+(activeComune.p ? ` (${activeComune.p})` : '') : '';

    if (activeComune) {
      // 1. MODALITÀ PROSSIMITÀ PER COMUNE
      if (activeChip && activeComuneName) {
        activeComuneName.textContent = activeComune.p ? `${originLabel}` : activeComune.n;
        activeChip.style.display = 'inline-flex';
      }

      // Calcola distanza per ciascuna OPT
      rows.forEach(row => {
        const lat = Number(row.dataset.lat);
        const lon = Number(row.dataset.lon);
        const dist = (Number.isFinite(lat) && Number.isFinite(lon))
          ? distanceKm(activeComune.lat, activeComune.lon, lat, lon)
          : 999999;
        row._distance = dist;

        let badge = row.querySelector('.geo-distance-badge');
        if (!badge) {
          badge = document.createElement('span');
          badge.className = 'geo-distance-badge';
          const titleEl = row.querySelector('h3');
          if (titleEl) titleEl.appendChild(badge);
          else row.prepend(badge);
        }
        badge.textContent = `${dist.toFixed(1).replace('.',',')} km in linea d’aria da ${activeComune.n}`;

        // Filtro per raggio chilometrico
        if (activeRadius === 'all') {
          row.hidden = false;
        } else {
          row.hidden = dist > Number(activeRadius);
        }
      });

      // Riordina fisicamente le schede dalla più vicina alla più lontana
      if (listContainer) {
        const sorted = rows.slice().sort((a, b) => a._distance - b._distance);
        sorted.forEach(r => listContainer.appendChild(r));
      }

      const visible = rows.filter(r => !r.hidden);
      if (visible.length > 0) {
        if (activeRadius === 'all') {
          count.innerHTML = `<strong>${visible.length}</strong> organizzazioni ordinate per vicinanza a <strong>${originLabel}</strong>`;
        } else {
          count.innerHTML = `<strong>${visible.length}</strong> organizzazioni trovate entro <strong>${activeRadius} km</strong> da <strong>${originLabel}</strong>`;
        }
      } else {
        const closest = rows.slice().sort((a, b) => a._distance - b._distance)[0];
        if(!closest){count.textContent='Non ci sono organizzazioni localizzate da mostrare.';}else count.innerHTML = `Nessuna organizzazione entro ${activeRadius} km da <strong>${activeComune.n}</strong>. La più vicina è <strong>${closest.dataset.name}</strong> a <strong>${closest._distance.toFixed(1)} km</strong> (${closest.dataset.city || ''}). Prova a selezionare un raggio maggiore.`;
      }

      // Invia coordinate e raggio alla mappa Leaflet
      if (mapEl) {
        mapEl.dispatchEvent(new CustomEvent('setorigin', {
          detail: {
            lat: activeComune.lat,
            lon: activeComune.lon,
            radius: activeRadius === 'all' ? null : Number(activeRadius),
            label: `${originLabel}`
          }
        }));
        mapEl.dispatchEvent(new Event('directoryfilter'));
      }

    } else {
      // 2. MODALITÀ RICERCA TESTUALE GENERICA (per nome o codice)
      if (activeChip) activeChip.style.display = 'none';

      rows.forEach(row => {
        row._distance = null;
        const badge = row.querySelector('.geo-distance-badge');
        if (badge) badge.remove();
      });

      let n = 0;
      rows.forEach(row => {
        row.hidden = !norm(row.dataset.name + ' ' + row.dataset.city + ' ' + row.dataset.code).includes(query);
        if (!row.hidden) n++;
      });

      if (rawVal.length > 0 && n === 0) {
        count.textContent = 'Nessuna organizzazione trovata. Prova con un altro nome o seleziona un comune campano dalla lista.';
      } else {
        count.textContent = n ? `${n} organizzazioni trovate` : 'Tutte le organizzazioni disponibili';
      }

      if (mapEl) {
        mapEl.dispatchEvent(new Event('clearorigin'));
        mapEl.dispatchEvent(new Event('directoryfilter'));
      }
    }
  }

  function selectComune(comune) {
    activeComune = comune;
    if (search) search.value = `${comune.n} (${comune.p})`;
    hideDropdown();
    render();
  }

  function clearComune() {
    activeComune = null;
    if (search) search.value = '';
    hideDropdown();
    render();
  }

  function showSuggestions(val) {
    if (!dropdown) return;
    const query = norm(val);
    if (query.length < 2 || comuniList.length === 0) {
      hideDropdown();
      return;
    }

    const starts = [];
    const contains = [];
    comuniList.forEach(c => {
      const cn = norm(c.n);
      if (cn.startsWith(query)) starts.push(c);
      else if (cn.includes(query)) contains.push(c);
    });
    const matches = [...starts, ...contains].slice(0, 8);

    if (matches.length === 0) {
      hideDropdown();
      return;
    }

    dropdown.innerHTML = '';
    matches.forEach(c => {
      const item = document.createElement('button');
      item.type='button'; item.setAttribute('role','option');item.setAttribute('aria-selected','false');
      item.className = 'public-comune-item';
      item.tabIndex = 0;
      item.innerHTML = `<span>📍 <strong>${c.n}</strong></span> <small class="text-muted">${c.p} · Campania</small>`;
      item.addEventListener('click', () => {
        selectComune(c);
      });
      dropdown.appendChild(item);
    });
    dropdown.hidden = false;
    search?.setAttribute('aria-expanded','true');
  }

  if (search) {
    search.addEventListener('input', () => {
      const raw = search.value.trim();
      const query = norm(raw);
      if (!query) {
        clearComune();
        return;
      }

      const match = findComune(raw);
      if (match && (norm(match.n) === query || norm(`${match.n} (${match.p})`) === query)) {
        activeComune = match;
        hideDropdown();
        render();
      } else {
        showSuggestions(raw);
        if (activeComune && norm(activeComune.n) !== query) {
          activeComune = null;
        }
        render();
      }
    });

    search.addEventListener('change', () => {
      const raw = search.value.trim();
      if (!raw) {
        clearComune();
        return;
      }
      const match = findComune(raw);
      if (match) {
        selectComune(match);
      }
    });

    search.addEventListener('keydown', e => {
      if (!dropdown || dropdown.hidden) {
        if (e.key === 'Enter') {
          const match = findComune(search.value);
          if (match) {
            e.preventDefault();
            selectComune(match);
          }
        }
        return;
      }

      const items = [...dropdown.querySelectorAll('.public-comune-item')];
      const activeIdx = items.findIndex(el => el.classList.contains('active'));

      if (e.key === 'ArrowDown') {
        e.preventDefault();
        const next = activeIdx < items.length - 1 ? activeIdx + 1 : 0;
        items.forEach((it,i)=>{it.classList.toggle('active',i===next);it.setAttribute('aria-selected',String(i===next));});
        items[next]?.scrollIntoView({ block: 'nearest' });
      } else if (e.key === 'ArrowUp') {
        e.preventDefault();
        const prev = activeIdx > 0 ? activeIdx - 1 : items.length - 1;
        items.forEach((it,i)=>{it.classList.toggle('active',i===prev);it.setAttribute('aria-selected',String(i===prev));});
        items[prev]?.scrollIntoView({ block: 'nearest' });
      } else if (e.key === 'Enter') {
        e.preventDefault();
        if (activeIdx >= 0 && items[activeIdx]) {
          items[activeIdx].click();
        } else {
          const match = findComune(search.value);
          if (match) selectComune(match);
        }
      } else if (e.key === 'Escape') {
        hideDropdown();
      }
    });
  }

  // Chiusura dropdown al click esterno
  document.addEventListener('click', e => {
    if (dropdown && !dropdown.contains(e.target) && e.target !== search) {
      hideDropdown();
    }
  });

  // Filtro raggio (15 km, 25 km, 50 km, Tutte)
  radiusBtns.forEach(btn => {
    btn.addEventListener('click', () => {
      radiusBtns.forEach(b => b.classList.remove('active'));
      btn.classList.add('active');
      activeRadius = btn.dataset.radius;
      render();
    });
  });

  // Reset comune
  if (clearComuneBtn) {
    clearComuneBtn.addEventListener('click', () => {
      clearComune();
    });
  }

  const searchForm=document.getElementById('public-search-form');
  searchForm?.addEventListener('submit',e=>{e.preventDefault();const match=findComune(search.value);if(match)selectComune(match);else render();hideDropdown();const title=document.getElementById('map-title');title?.setAttribute('tabindex','-1');title?.focus({preventScroll:true});document.getElementById('trova-aiuto')?.scrollIntoView({behavior:'smooth',block:'start'});});
  const locationButton=document.getElementById('public-location'),locationStatus=document.getElementById('public-location-status');
  locationButton?.addEventListener('click',()=>{
    if(!navigator.geolocation){locationStatus.textContent='Posizione non disponibile. Puoi cercare il tuo comune.';return;}
    locationButton.disabled=true;locationStatus.textContent='Attendo il permesso per usare la posizione…';
    navigator.geolocation.getCurrentPosition(async position=>{
      try {
        const lat=position.coords.latitude,lon=position.coords.longitude;
        const response=await fetch(mapEl.dataset.boundary);if(!response.ok)throw new Error();
        const rings=(await response.text()).trim().split(/\r?\n\s*\r?\n/).map(r=>r.trim().split(/\r?\n/).map(row=>row.split(',').map(Number)));
        let inside=false;for(const ring of rings)for(let i=0,j=ring.length-1;i<ring.length;j=i++){const [ax,ay]=ring[i],[bx,by]=ring[j];if((ay>lat)!==(by>lat)&&lon<(bx-ax)*(lat-ay)/(by-ay)+ax)inside=!inside;}
        if(!inside){locationStatus.textContent='La posizione rilevata è fuori dalla Campania. Cerca un comune campano per esplorare la rete.';return;}
        activeComune={n:'la tua posizione',p:'',lat,lon};search.value='';hideDropdown();render();locationStatus.textContent='Risultati ordinati dalla posizione rilevata. Le distanze sono in linea d’aria.';document.getElementById('trova-aiuto')?.scrollIntoView({behavior:'smooth'});
      }catch(_){locationStatus.textContent='Non riesco a usare la posizione. Puoi cercare il comune manualmente.';}finally{locationButton.disabled=false;}
    },()=>{locationButton.disabled=false;locationStatus.textContent='Posizione non disponibile o permesso negato. Cerca il comune manualmente.';},{enableHighAccuracy:false,timeout:10000,maximumAge:60000});
  });
  // Toggle password login
  const toggle = document.getElementById('toggle-password');
  const password = document.getElementById('password');
  if (toggle && password) {
    toggle.addEventListener('click', () => {
      const show = password.type === 'password';
      password.type = show ? 'text' : 'password';
      toggle.textContent = show ? 'Nascondi' : 'Mostra';
      toggle.setAttribute('aria-pressed', String(show));
    });
  }

  render();
})();
