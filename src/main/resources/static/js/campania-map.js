/* Leaflet street map. Distance ranking and office coordinates remain local to PICUS. */
(() => {
  const boundaries = new Map(), contexts = new Map();
  const controllers = new WeakMap(), disposers = new WeakMap(), initializations = new WeakMap();

  function loadBoundary(url) {
    if (!boundaries.has(url)) boundaries.set(url, fetch(url).then(response => {
      if (!response.ok) throw new Error('Confine non disponibile');
      return response.text();
    }).then(text => text.trim().split(/\r?\n\s*\r?\n/).map(ring =>
      ring.trim().split(/\r?\n/).map(line => {
        const [lon, lat] = line.split(',').map(Number); return [lat, lon];
      })
    )).catch(error => { boundaries.delete(url); throw error; }));
    return boundaries.get(url);
  }
  function loadContext(url) {
    if (!url) return Promise.resolve(null);
    if (!contexts.has(url)) contexts.set(url, fetch(url).then(response => {
      if (!response.ok) throw new Error('Province non disponibili');
      return response.json();
    }).catch(error => { contexts.delete(url); throw error; }));
    return contexts.get(url);
  }
  function element(tag, text, parent, className) {
    const node = document.createElement(tag); node.textContent = text;
    if (className) node.className = className;
    parent.appendChild(node); return node;
  }
  function contains(rings, latitude, longitude) {
    if (!Number.isFinite(latitude) || !Number.isFinite(longitude)) return false;
    let inside = false;
    for (const ring of rings) {
      for (let i=0,j=ring.length-1; i<ring.length; j=i++) {
        const [ay,ax]=ring[i], [by,bx]=ring[j];
        const cross=(longitude-ax)*(by-ay)-(latitude-ay)*(bx-ax);
        if (Math.abs(cross)<1e-12 && longitude>=Math.min(ax,bx) && longitude<=Math.max(ax,bx)
            && latitude>=Math.min(ay,by) && latitude<=Math.max(ay,by)) return true;
        if ((ay>latitude)!==(by>latitude) && longitude<(bx-ax)*(latitude-ay)/(by-ay)+ax) inside=!inside;
      }
    }
    return inside;
  }
  async function init(container) {
    if (controllers.has(container)) return;
    controllers.set(container, null);
    const canvas=container.querySelector('.geo-map-canvas'), message=container.querySelector('.geo-map-message');
    const providerPicker=container.closest('[data-provider-picker-modal]') || container.closest('[data-provider-picker-inline]');
    let map, resizeObserver;
    try {
      if (!window.L) throw new Error('Leaflet non disponibile');
      const [rings, context, towns]=await Promise.all([
        loadBoundary(container.dataset.boundary), loadContext(container.dataset.context).catch(()=>null),
        container.dataset.mode==='providers' ? loadContext(container.dataset.towns).catch(()=>null) : Promise.resolve(null)
      ]);
      if (!container.isConnected) return;
      const L=window.L;
      const read=key=>container.dataset[key]===undefined || container.dataset[key]==='' ? NaN : Number(container.dataset[key]);
      const latitude=read('lat'), longitude=read('lon'), radius=read('radius');
      const hasOrigin=contains(rings,latitude,longitude);
      map=L.map(canvas, {
        preferCanvas:true, zoomControl:true, minZoom:5, maxZoom:18, zoomSnap:.25,
        maxBounds:[[34,5],[48.5,20]], maxBoundsViscosity:.7,
        doubleClickZoom:container.dataset.mode!=='office'
      });
      map.setView([40.9,14.8],8);
      map.zoomControl.setPosition('topleft');
      map.attributionControl.addAttribution('Confini: ISTAT / geojson-italy, CC BY 4.0');
      L.control.scale({imperial:false, position:'bottomleft'}).addTo(map);
      const status=element('p','',container,'geo-map-status');status.hidden=true;
      let tileErrors=0;
      const tiles=L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
        maxZoom:19, updateWhenIdle:true,
        attribution:'&copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">OpenStreetMap</a> contributors'
      });
      tiles.on('loading',()=>{tileErrors=0;});
      tiles.on('tileerror',()=>{
        tileErrors++;status.hidden=false;
        status.textContent='Cartografia stradale non disponibile. Verifica la connessione Internet; sedi, province e distanze restano consultabili.';
      });
      tiles.on('load',()=>{if (!tileErrors) {status.hidden=true;status.textContent='';}});
      // Local vectors are a readable fallback if street tiles are temporarily unavailable.
      const toLatLng=rings=>rings.map(r=>r.map(([lon,lat])=>[lat,lon]));
      if (context) context.italy.filter(region=>region.name!=='Campania').forEach(region=>{
        L.polygon(toLatLng(region.rings), {color:'#8e969e',weight:.7,fillColor:'#929aa3',fillOpacity:.27,interactive:false}).addTo(map);
      });
      L.polygon(rings,{color:'#4e7046',weight:2,fillColor:'#91b87d',fillOpacity:.08,interactive:false}).addTo(map);
      if (context) context.provinces.forEach(province=>{
        const name=document.createElement('span');name.textContent=province.name;
        L.polygon(toLatLng(province.rings),{color:'#59714f',weight:1.5,fill:false,opacity:.85})
          .bindTooltip(name,{sticky:true}).addTo(map);
      });
      let searchBounds=L.latLngBounds(rings.flat());
      const rangeLatitude=container.dataset.mode==='providers'?read('distanceLat'):latitude;
      const rangeLongitude=container.dataset.mode==='providers'?read('distanceLon'):longitude;
      const hasRange=contains(rings,rangeLatitude,rangeLongitude) && Number.isFinite(radius) && radius>=0;
      if (hasRange) {
        const circle=L.circle([rangeLatitude,rangeLongitude], {radius:radius*1000,color:'#d78b16',weight:2,dashArray:'7 5',fillColor:'#e8a330',fillOpacity:.09,interactive:false}).addTo(map);
        searchBounds=circle.getBounds();container.classList.add('geo-range-active');
      }
      const reset=()=>map.fitBounds(searchBounds,{padding:[30,35],maxZoom:14,animate:false});
      const icon=(origin,count=1)=>L.divIcon({
        className:'geo-map-pin'+(origin?' origin':''), html:origin?'⌂':String(count),
        iconSize:origin?[34,34]:[30,30],iconAnchor:origin?[17,17]:[15,15]
      });
      let originMarker;
      function drawOrigin(lat,lon) {
        if (originMarker) { map.removeLayer(originMarker);originMarker=null; }
        if (!contains(rings,lat,lon)) return;
        originMarker=L.marker([lat,lon],{icon:icon(true),title:container.dataset.mode==='office'?'Sede selezionata':'OPT richiedente',zIndexOffset:1000}).addTo(map);
        const label=document.createElement('strong');label.textContent=container.dataset.mode==='office'?'Sede selezionata':'OPT richiedente';
        originMarker.bindTooltip(label,{direction:'top'});
      }
      // Distance filters use the person's municipality; the OPT office remains a separate marker.
      const normalizeTown=value=>(value || '').normalize('NFD').replace(/[̀-ͯ]/g,'')
        .toLocaleLowerCase('it').replace(/[’‘]/g,"'").replace(/\s+/g,' ').trim();
      const townLabel=town=>town.n+' ('+town.p+')';
      const resolveTown=value=>{
        const query=normalizeTown(value);
        return (Array.isArray(towns)?towns:[]).find(town=>
          normalizeTown(townLabel(town))===query || normalizeTown(town.n)===query);
      };
      const requesterTown=resolveTown(container.dataset.requesterTown);
      let searchedTownMarker;
      const focusTown=town=>{map.invalidateSize({pan:false});map.setView([town.lat,town.lon],12,{animate:false});};
      const focusRequester=()=>{if(requesterTown)focusTown(requesterTown);else reset();};
      const fitInitialView=()=>{if(container.dataset.mode==='providers' && requesterTown && !hasRange)focusRequester();else reset();};
      if (requesterTown) {
        const label=document.createElement('strong');label.textContent='Comune dell’assistito: '+townLabel(requesterTown);
        L.marker([requesterTown.lat,requesterTown.lon],{icon:L.divIcon({className:'geo-town-pin geo-requester-pin',html:'',iconSize:[20,20],iconAnchor:[10,10]}),zIndexOffset:2000,title:'Comune dell’assistito: '+townLabel(requesterTown)})
          .addTo(map).bindTooltip(label,{direction:'top',permanent:true,offset:[0,-10]});
      }
      const requesterButton=container.querySelector('[data-map-requester]');
      if(requesterButton){requesterButton.disabled=!requesterTown;requesterButton.addEventListener('click',focusRequester);}
      const searchRoot=container.closest('.geo-results');
      const searchForm=searchRoot?.querySelector('.geo-town-search');
      const townOptions=searchForm?.querySelector('datalist');
      if(townOptions && Array.isArray(towns)) towns.forEach(town=>{
        const option=document.createElement('option');option.value=townLabel(town);townOptions.appendChild(option);
      });
      const searchTown=value=>{
        const feedback=searchForm?.querySelector('.geo-town-feedback');
        const town=resolveTown(value);
        if(!town){if(feedback)feedback.textContent=Array.isArray(towns)?'Comune non trovato. Seleziona un comune della Campania dall’elenco.':'Elenco comuni non disponibile. Ricarica la pagina per riprovare.';return;}
        if(searchedTownMarker){map.removeLayer(searchedTownMarker);searchedTownMarker=null;}
        const isRequester=town===requesterTown;
        if(!isRequester){
          const label=document.createElement('strong');label.textContent='Comune cercato: '+townLabel(town);
          searchedTownMarker=L.marker([town.lat,town.lon],{icon:L.divIcon({className:'geo-town-pin geo-searched-pin',html:'',iconSize:[18,18],iconAnchor:[9,9]}),zIndexOffset:1900,title:'Comune cercato: '+townLabel(town)})
            .addTo(map).bindTooltip(label,{direction:'top',permanent:true,offset:[0,-10]});
        }
        const key=searchRoot?.querySelector('.geo-search-key');if(key)key.hidden=isRequester;
        if(feedback)feedback.textContent=townLabel(town)+(isRequester?' — comune dell’assistito.':' — comune cercato. Il punto rosso resta sul comune dell’assistito.');
        focusTown(town);
      };
      if(container.dataset.mode==='providers' && !requesterTown && container.dataset.requesterTown){
        const feedback=searchForm?.querySelector('.geo-town-feedback');
        if(feedback)feedback.textContent='Comune richiedente non localizzato: cercalo nell’elenco per visualizzarlo sulla mappa.';
      }
      // Providers are added after the origin; offset coincident provider markers in pixels only.
      drawOrigin(latitude,longitude);
      const groups=new Map();
      if (container.dataset.mode==='providers' || container.dataset.mode==='public') {
        const root=container.closest('.geo-results');
        root.querySelectorAll('.geo-provider[data-lat][data-lon]').forEach(row=>{
          const lat=Number(row.dataset.lat),lon=Number(row.dataset.lon),key=lat+','+lon;
          if (!groups.has(key)) groups.set(key,{lat,lon,rows:[]});groups.get(key).rows.push(row);
        });
        groups.forEach(group=>{
          const popup=document.createElement('div');
          if (group.rows.length>1) element('div',group.rows.length+' erogatori in questo punto demo',popup,'fw-semibold mb-2');
          group.rows.forEach(row=>{
            const details=element('div','',popup,'geo-map-popup-row');
            element('strong',row.dataset.name+' · '+row.dataset.code,details);
            element('div',[row.dataset.address || row.dataset.city,row.querySelector('.geo-distance, .geo-distance-badge')?.textContent].filter(Boolean).join(' · '),details);
            if(row.dataset.demo==='true')element('div','Sede fittizia — demo, non recarti a questo indirizzo.',details,'geo-demo');
            if(root.dataset.mapOnly !== undefined) {
              const link=element('a','Apri scheda OPT',details,'btn btn-sm btn-outline-primary');
              link.href=row.dataset.profileUrl;
              return;
            }
            const button=element('button','Vedi nell’elenco',details,'btn btn-sm btn-outline-primary');button.type='button';
            button.addEventListener('click',()=>{
              root.querySelectorAll('.geo-selected').forEach(r=>r.classList.remove('geo-selected'));row.classList.add('geo-selected');
              container.closest('dialog')?.close();
              if(providerPicker){providerPicker.classList.remove('is-map-expanded');const expand=container.querySelector('[data-map-expand]');if(expand)expand.textContent='Espandi';map.invalidateSize({pan:false});}
              row.scrollIntoView({behavior:'smooth',block:'nearest'});row.focus({preventScroll:true});
            });
          });
          const sameOrigin=hasOrigin && group.lat===latitude && group.lon===longitude;
          const markerIcon=icon(false,group.rows.length);
          // Keep colocated requester and providers independently clickable without changing coordinates.
          if (sameOrigin) markerIcon.options.iconAnchor=[-8,15];
          if(requesterTown && Math.abs(group.lat-requesterTown.lat)<0.0001 && Math.abs(group.lon-requesterTown.lon)<0.0001)markerIcon.options.iconAnchor=[36,15];
          group.marker=L.marker([group.lat,group.lon],{icon:markerIcon,title:group.rows.map(r=>r.dataset.name+' '+r.dataset.code).join(', ')})
            .bindPopup(popup,{maxWidth:310}).addTo(map);
          group.marker.on('popupopen',()=>{message.textContent=group.rows.map(r=>r.dataset.name+' · '+r.dataset.code).join(' / ');});
        });
        if(container.dataset.mode==='public') {
          let publicSearchMarker = null;
          let publicSearchCircle = null;
          let searchPoint = null;

          container.addEventListener('setorigin', (e) => {
            const data = e.detail;
            if (!data || !Number.isFinite(data.lat) || !Number.isFinite(data.lon)) return;
            searchPoint = [data.lat, data.lon];
            if (publicSearchMarker) { map.removeLayer(publicSearchMarker); publicSearchMarker = null; }
            if (publicSearchCircle) { map.removeLayer(publicSearchCircle); publicSearchCircle = null; }

            const searchIcon = L.divIcon({
              className: 'geo-map-pin origin',
              html: '📍',
              iconSize: [34, 34],
              iconAnchor: [17, 17]
            });
            publicSearchMarker = L.marker([data.lat, data.lon], {
              icon: searchIcon,
              title: data.label || 'Punto cercato',
              zIndexOffset: 1200
            }).addTo(map);

            const tip = document.createElement('strong');
            tip.textContent = data.label || 'Punto cercato';
            publicSearchMarker.bindTooltip(tip, { direction: 'top', permanent: false });

            if (Number.isFinite(data.radius) && data.radius > 0) {
              publicSearchCircle = L.circle([data.lat, data.lon], {
                radius: data.radius * 1000,
                color: '#2d6a4f',
                weight: 2,
                dashArray: '6 4',
                fillColor: '#52b788',
                fillOpacity: 0.08,
                interactive: false
              }).addTo(map);
            }
          });

          container.addEventListener('clearorigin', () => {
            searchPoint = null;
            if (publicSearchMarker) { map.removeLayer(publicSearchMarker); publicSearchMarker = null; }
            if (publicSearchCircle) { map.removeLayer(publicSearchCircle); publicSearchCircle = null; }
          });

          const filterDirectory=()=>{
            map.closePopup();
            groups.forEach(group=>{
              const visible=group.rows.some(row=>!row.hidden);
              if(visible&&!map.hasLayer(group.marker))group.marker.addTo(map);
              if(!visible&&map.hasLayer(group.marker))map.removeLayer(group.marker);
              group.rows.forEach((row,index)=>{
                const popup=group.marker.getPopup().getContent();
                const popupRows = popup.querySelectorAll('.geo-map-popup-row');
                if (popupRows[index]) {
                  popupRows[index].hidden=row.hidden;
                  const meta=popupRows[index].querySelector('div');
                  if(meta)meta.textContent=[row.dataset.address||row.dataset.city,row.querySelector('.geo-distance, .geo-distance-badge')?.textContent].filter(Boolean).join(' · ');
                }
              });
            });
            const visible=[...groups.values()].filter(group=>group.rows.some(row=>!row.hidden));
            const pts = visible.map(group=>[group.lat,group.lon]);
            if (searchPoint) pts.push(searchPoint);
            if (publicSearchCircle && visible.length) {
              map.fitBounds(publicSearchCircle.getBounds(), {padding:[25,25], maxZoom:13});
            } else if(pts.length) {
              map.fitBounds(pts,{padding:[35,35],maxZoom:12});
            } else {
              reset();
            }
          };
          container.addEventListener('directoryfilter',filterDirectory);
          filterDirectory();
        }
        controllers.set(container,{searchTown,refreshView(){map.invalidateSize({pan:false});fitInitialView();},showProvider(code){
          const group=[...groups.values()].find(g=>g.rows.some(row=>row.dataset.code===code));if (!group) return;
          root.querySelectorAll('.geo-selected').forEach(row=>row.classList.remove('geo-selected'));
          group.rows.find(row=>row.dataset.code===code)?.classList.add('geo-selected');
          map.setView([group.lat,group.lon],Math.max(map.getZoom(),12),{animate:false});group.marker.openPopup();
        }});
        message.textContent=groups.size?'Seleziona un erogatore sulla mappa per vedere nome, codice e distanza.':'Nessun erogatore per questo filtro. Prova ad ampliare il raggio.';
      } else {
        const form=container.closest('form'),lat=form.elements.latitude,lon=form.elements.longitude;
        const refresh=()=>drawOrigin(lat.value===''?NaN:Number(lat.value),lon.value===''?NaN:Number(lon.value));
        lat.addEventListener('input',refresh);lon.addEventListener('input',refresh);
        map.on('click',event=>{
          if (!contains(rings,event.latlng.lat,event.latlng.lng)) {
            message.textContent='Scegli un punto all’interno della Campania.';return;
          }
          lat.value=event.latlng.lat.toFixed(6);lon.value=event.latlng.lng.toFixed(6);refresh();
          message.textContent='Posizione selezionata. Completa indirizzo, comune e CAP e salva la sede.';
        });
        message.textContent='Clicca sulla sede in Campania per impostare la posizione. Puoi ingrandire fino alle singole strade.';
      }
      container.querySelectorAll('[data-map-zoom]').forEach(button=>button.addEventListener('click',()=>{
        const action=button.dataset.mapZoom;if(action==='reset')reset();else if(action==='in')map.zoomIn();else map.zoomOut();
      }));
      container.querySelector('[data-map-expand]')?.addEventListener('click',()=>{
        if(providerPicker){
          const expanded=providerPicker.classList.toggle('is-map-expanded');
          container.querySelector('[data-map-expand]').textContent=expanded?'Mostra elenco':'Espandi';
          container.querySelector('[data-map-expand]').setAttribute('aria-expanded',String(expanded));
          map.invalidateSize({pan:false});fitInitialView();return;
        }
        const dialog=document.createElement('dialog');dialog.className='geo-map-dialog';dialog.setAttribute('aria-label','Mappa erogatori ingrandita');
        const heading=element('div','',dialog,'geo-map-dialog-heading');element('strong','Erogatori in Campania',heading);
        const close=element('button','Chiudi mappa',heading,'btn btn-outline-secondary btn-sm');close.type='button';
        const placeholder=document.createComment('map position');container.before(placeholder);dialog.appendChild(container);document.body.appendChild(dialog);
        const expand=container.querySelector('[data-map-expand]');expand.hidden=true;close.addEventListener('click',()=>dialog.close());
        dialog.addEventListener('close',()=>{placeholder.replaceWith(container);expand.hidden=false;dialog.remove();map.invalidateSize({pan:false});});
        dialog.showModal();map.invalidateSize({pan:false});fitInitialView();
      });
      resizeObserver=new ResizeObserver(()=>{if(container.isConnected)map.invalidateSize({pan:false});});resizeObserver.observe(canvas);
      disposers.set(container,()=>{resizeObserver.disconnect();map.remove();});
      if(providerPicker?.classList.contains('is-map-expanded')){const expand=container.querySelector('[data-map-expand]');if(expand)expand.textContent='Mostra elenco';}
      fitInitialView();tiles.addTo(map);
      if (!context) message.textContent+=' Confini provinciali non disponibili: ricarica per riprovare.';
    } catch(error) {
      resizeObserver?.disconnect();map?.remove();
      message.textContent=container.closest('[data-map-only]') ? 'Mappa non disponibile. Ricarica la pagina oppure consulta le sedi in Organizzazioni e operatori.' : 'Mappa non disponibile. Puoi continuare a usare l’elenco degli erogatori e i campi delle coordinate.';
    }
  }
  const ensureInit=container=>{
    if(!initializations.has(container))initializations.set(container,init(container));
    return initializations.get(container);
  };
  const observer=new IntersectionObserver(entries=>entries.forEach(e=>{if(e.isIntersecting){observer.unobserve(e.target);ensureInit(e.target);}}));
  const observe=root=>root.querySelectorAll('.campania-map').forEach(map=>observer.observe(map));observe(document);
  document.addEventListener('ticket:panelshown',async event=>{
    if(event.detail?.name!=='assignment')return;
    const map=event.detail.panel.querySelector('.campania-map');if(!map)return;
    await ensureInit(map);controllers.get(map)?.refreshView();
  });
  document.addEventListener('shown.bs.modal',async event=>{
    if(!event.target.matches('[data-provider-picker-modal]'))return;
    const map=event.target.querySelector('.campania-map');if(!map)return;
    await ensureInit(map);controllers.get(map)?.refreshView();
  });
  let request;
  document.addEventListener('change',e=>{if(e.target.matches('.geo-radius-form select'))e.target.form.requestSubmit();});
  document.addEventListener('submit',async e=>{
    const form=e.target;
    if(form.matches('.geo-town-search')){
      e.preventDefault();
      const map=form.closest('.geo-results').querySelector('.campania-map');
      const details=map.closest('details');if(details)details.open=true;
      const button=form.querySelector('button[type="submit"]');button.disabled=true;
      try{
        await ensureInit(map);
        const controller=controllers.get(map);
        if(controller)controller.searchTown(new FormData(form).get('town'));
        else form.querySelector('.geo-town-feedback').textContent='Mappa non disponibile. Ricarica la pagina per riprovare.';
      }finally{button.disabled=false;}
      return;
    }
    if(!form.matches('.geo-radius-form'))return;e.preventDefault();request?.abort();const current=new AbortController();request=current;
    const root=form.closest('.geo-results'),url=new URL(form.action,location.href),radius=new FormData(form).get('radiusKm');
    if(radius)url.searchParams.set('radiusKm',radius);else url.searchParams.delete('radiusKm');root.classList.add('is-loading');root.setAttribute('aria-busy','true');
    try {
      const response=await fetch(url,{signal:current.signal});if(!response.ok)throw new Error();
      const page=new DOMParser().parseFromString(await response.text(),'text/html'),next=page.querySelector('.geo-results');if(!next)throw new Error();if(current.signal.aborted)return;
      const map=root.querySelector('.campania-map');disposers.get(map)?.();observer.unobserve(map);root.replaceWith(next);observe(next);
      const appliedRadius=next.querySelector('#radiusKm')?.value;
      if(appliedRadius)url.searchParams.set('radiusKm',appliedRadius);else url.searchParams.delete('radiusKm');
      history.replaceState(null,'',url.pathname+url.search+location.hash);next.querySelector('#radiusKm')?.focus({preventScroll:true});
    } catch(error) {
      if(error.name!=='AbortError')root.querySelector('.geo-map-message').textContent='Non è stato possibile aggiornare il raggio. I risultati mostrano ancora il filtro precedente; premi Filtra per riprovare.';
    } finally {if(!current.signal.aborted){root.classList.remove('is-loading');root.removeAttribute('aria-busy');}}
  });
  document.addEventListener('click',async e=>{
    const button=e.target.closest('[data-show-provider]');if(!button)return;const map=button.closest('.geo-results').querySelector('.campania-map');const details=map.closest('details');if(details)details.open=true;await ensureInit(map);controllers.get(map)?.showProvider(button.dataset.showProvider);map.scrollIntoView({behavior:'smooth',block:'nearest'});
  });
  const selected=new URLSearchParams(location.search).get('organization'),selector=document.getElementById('optSelector');
  if(selected&&selector&&Array.from(selector.options).some(o=>o.value===selected)){selector.value=selected;selector.dispatchEvent(new Event('change'));}
})();
