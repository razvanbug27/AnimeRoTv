/* AnimeRoTV Smart TV remote adapter. Only consumes delivered, app-owned keys. */
(function (root, factory) {
    var api = factory();
    if (typeof module === 'object' && module.exports) module.exports = api;
    else if (root && root.document) api.install(root);
})(typeof window !== 'undefined' ? window : null, function () {
    'use strict';
    var names = {
        ArrowUp:'up', Up:'up', ArrowDown:'down', Down:'down', ArrowLeft:'left', Left:'left', ArrowRight:'right', Right:'right',
        Enter:'ok', OK:'ok', Select:'ok', Accept:'ok', Escape:'back', Esc:'back', BrowserBack:'back', Back:'back', GoBack:'back',
        MediaPlay:'play', Play:'play', MediaPause:'pause', Pause:'pause', MediaPlayPause:'toggle', PlayPause:'toggle',
        MediaStop:'stop', Stop:'stop', MediaFastForward:'forward', FastForward:'forward', MediaRewind:'rewind', Rewind:'rewind',
        MediaTrackNext:'next', MediaNextTrack:'next', MediaTrackPrevious:'previous', MediaPreviousTrack:'previous',
        ColorF0Red:'red', ColorF1Green:'green', ColorF2Yellow:'yellow', ColorF3Blue:'blue',
        Red:'red', Green:'green', Yellow:'yellow', Blue:'blue'
    };
    var legacy = {13:'ok',27:'back',37:'left',38:'up',39:'right',40:'down',403:'red',404:'green',405:'yellow',406:'blue',
        412:'rewind',413:'stop',415:'play',417:'forward',19:'pause',461:'back',10009:'back',10252:'toggle',
        10232:'previous',10233:'next'};
    var media = ['play','pause','toggle','stop','forward','rewind','next','previous'];
    var mediaNames = ['MediaPlay','MediaPause','MediaPlayPause','MediaStop','MediaFastForward','MediaRewind','MediaTrackNext','MediaTrackPrevious'];
    var diagnosticNames = ['ColorF0Red','ColorF1Green','ColorF2Yellow','ColorF3Blue','0','1','2','3','4','5','6','7','8','9'];
    function command(event) {
        var key = event.key || '', code = event.keyCode || event.which || 0;
        if (Object.prototype.hasOwnProperty.call(names,key)) return names[key];
        if (/^[0-9]$/.test(key)) return 'digit:' + key;
        if (/^(Power|Home|Volume|AudioVolume|Channel|Launch|Standby|WakeUp)/.test(key)) return null;
        if (code >= 400 && Object.prototype.hasOwnProperty.call(legacy,code)) return legacy[code];
        if (key && key !== 'Unidentified') return null;
        if (code >= 48 && code <= 57) return 'digit:' + (code-48);
        if (code >= 96 && code <= 105) return 'digit:' + (code-96);
        return legacy[code] || null;
    }
    function platform(win) {
        var ua = win.navigator.userAgent || '';
        if (win.tizen && win.tizen.tvinputdevice) return 'Samsung Tizen (API)';
        if (/Tizen|SamsungBrowser.*TV|Samsung SmartTV/i.test(ua)) return 'Samsung TV / browser';
        if (win.webOS || /webOS|Web0S|LG Browser|NetCast/i.test(ua)) return 'LG webOS';
        if (/AnimeRoTvNative|AnimeRoTvCursor/i.test(ua)) return 'AnimeRoTV Android TV';
        if (/Android/i.test(ua)) return 'Android TV / browser';
        return 'Browser TV (platformă neconfirmată)';
    }
    function click(doc, id) {
        var node = doc.getElementById(id);
        if (!node || node.disabled) return false;
        node.click(); return true;
    }
    function directStage(doc) {
        var stage = doc.querySelector('#modal.open #atvStage.expanded');
        if (!stage || stage.querySelector('iframe')) return null;
        var video = stage.querySelector('#atvScreen video');
        return video ? {stage:stage,video:video} : null;
    }
    function requestPlay(video) {
        try {
            var p=video.play();
            if(p && typeof p.catch === 'function') p.catch(function(){});
        } catch (_) {}
    }
    function handleMedia(doc, action) {
        if (media.indexOf(action) < 0) return false;
        var current = directStage(doc);
        if (!current) return false;
        if (doc.querySelector('#profiles:not([hidden]), dialog[open], #atvRemoteTest:not([hidden])')) return false;
        var stage = current.stage, v = current.video;
        if (typeof stage.atvShowControls === 'function') stage.atvShowControls();
        switch(action) {
            case 'play': requestPlay(v); break;
            case 'pause': v.pause(); break;
            case 'toggle': if(v.paused)requestPlay(v);else v.pause();break;
            case 'stop': click(doc,'atvExpand');break;
            case 'forward': case 'rewind':
                if (isFinite(v.duration) && v.duration > 0) {
                    v.currentTime = Math.max(0, Math.min(v.duration, v.currentTime + (action === 'forward' ? 10 : -10)));
                }
                break;
            case 'next': case 'previous':
                if (click(doc, action === 'next' ? 'atvNext' : 'atvPrev')) {
                    if (!click(doc,'atvPlay')) click(doc,'atvExpand');
                }
                break;
        }
        return true;
    }
    function install(win) {
        var doc = win.document;
        if (!doc.documentElement.classList.contains('atv-tv') || win.__atvRemoteExperience) return;
        win.__atvRemoteExperience = true;
        var diagnostic = null, diagnosticOutput = null, diagnosticReturn = null, lastSeek = 0;
        var registered = [], registrationApi = null, supported = [], registrationsQueued = false;
        var diagOpen = function(){return !!diagnostic && !diagnostic.hidden;};
        function refreshRegistrations() {
            registrationsQueued=false;
            if (!registrationApi) return;
            var want = diagOpen() ? mediaNames.concat(diagnosticNames) : directStage(doc) ? mediaNames : [];
            registered.slice().forEach(function(n){
                if(want.indexOf(n) >= 0)return;
                try {registrationApi.unregisterKey(n);registered.splice(registered.indexOf(n),1);} catch(_){}
            });
            want.forEach(function(n){
                if(registered.indexOf(n)>=0||supported.indexOf(n)<0)return;
                try {registrationApi.registerKey(n);registered.push(n);} catch(_){}
            });
        }
        function scheduleRegistrations(){
            if(!registrationApi||registrationsQueued)return;
            registrationsQueued=true;
            win.requestAnimationFrame(refreshRegistrations);
        }
        try {
            var input = win.tizen && win.tizen.tvinputdevice;
            if (input && typeof input.getSupportedKeys === 'function') {
                supported = input.getSupportedKeys().map(function(k){return k.name;});
                registrationApi=input;
                var modal=doc.getElementById('modal');
                if(modal && win.MutationObserver)new win.MutationObserver(scheduleRegistrations).observe(modal,{subtree:true,childList:true,attributes:true,attributeFilter:['class']});
                win.addEventListener('pagehide',function(){
                    registered.slice().forEach(function(n){try{registrationApi.unregisterKey(n);}catch(_){}});
                    registered=[];
                });
            }
        } catch (_) {registrationApi=null;}
        function closeDiagnostic() {
            if (!diagOpen()) return false;
            diagnostic.hidden=true;
            if(diagnostic.open && typeof diagnostic.close === 'function')diagnostic.close();
            if(diagnosticReturn && diagnosticReturn.isConnected)diagnosticReturn.focus({preventScroll:true});
            diagnosticReturn=null;
            refreshRegistrations();
            return true;
        }
        function openDiagnostic() {
            if(diagOpen())return;
            diagnosticReturn=doc.activeElement;
            if(!diagnostic){
                diagnostic=doc.createElement('dialog');
                diagnostic.id='atvRemoteTest';
                diagnostic.setAttribute('role','dialog');
                diagnostic.setAttribute('aria-label','Diagnostic telecomandă');
                diagnostic.hidden=true;
                var heading=doc.createElement('h2');heading.textContent='Test telecomandă';
                var desc=doc.createElement('p');desc.textContent='Apasă orice tastă livrată aplicației. BACK / ESC închide testul. Tastele sistemului pot să nu ajungă aici.';
                diagnosticOutput=doc.createElement('pre');diagnosticOutput.setAttribute('aria-live','polite');
                var close=doc.createElement('button');close.type='button';close.className='btn ghost';close.textContent='Închide';close.onclick=closeDiagnostic;
                diagnostic.append(heading,desc,diagnosticOutput,close);
                diagnostic.addEventListener('cancel',function(e){e.preventDefault();closeDiagnostic();});
                doc.body.appendChild(diagnostic);
            }
            diagnostic.hidden=false;
            diagnosticOutput.textContent='Platformă: '+platform(win)+'\nAștept o comandă…';
            if(typeof diagnostic.showModal==='function'){try{diagnostic.showModal();}catch(_){}}
            else diagnostic.setAttribute('open','');
            diagnostic.tabIndex=-1;diagnostic.focus({preventScroll:true});
            refreshRegistrations();
        }
        function handleBack() {
            if(closeDiagnostic())return true;
            var ending=doc.querySelector('#modal.open [data-atv-ending-dismiss]');
            if(ending){ending.click();return true;}
            if(doc.querySelector('#profiles:not([hidden])'))return false;
            if(typeof win.atvSyncClose==='function'&&win.atvSyncClose())return true;
            if(typeof win.atvCloseSmartSearch==='function'&&win.atvCloseSmartSearch())return true;
            if(doc.querySelector('#cinemaTvSettings:not([hidden])')&&click(doc,'cinemaSettings'))return true;
            if(doc.querySelector('#modal.open #atvStage.expanded')&&click(doc,'atvExpand'))return true;
            if(doc.querySelector('#modal.open')){
                var close=doc.querySelector('#modal .close');
                if(close){close.click();return true;}
            }
            return false;
        }
        win.atvHandleRemoteMedia=function(action){return handleMedia(doc,action);};
        win.atvHandleRemoteBack=handleBack;
        win.atvOpenRemoteDiagnostic=openDiagnostic;
        var details=doc.querySelector('#homeCustomize details');
        if(details&&!doc.getElementById('atvWebRemoteTest')){
            var button=doc.createElement('button');button.id='atvWebRemoteTest';button.type='button';button.className='btn ghost';button.textContent='Test telecomandă';button.onclick=openDiagnostic;details.appendChild(button);
        }
        function editable(node) {
            return node && node.closest && node.closest('input,textarea,select,iframe,[contenteditable=true]');
        }
        function consume(event) {event.preventDefault();event.stopImmediatePropagation();}
        function keydown(event) {
            if(event.__atvTranslated||event.defaultPrevented||event.isComposing||event.ctrlKey||event.altKey||event.metaKey)return;
            var action=command(event), active=doc.activeElement;
            if(diagOpen()){
                if(action==='back'){consume(event);if(!event.repeat)closeDiagnostic();return;}
                if(!action && /^(Power|Home|Volume|AudioVolume|Channel|Launch)/.test(event.key||''))return;
                diagnosticOutput.textContent='Platformă: '+platform(win)+'\nEvent key: '+(event.key||'—')+'\nEvent code: '+(event.code||'—')+'\nKey code: '+(event.keyCode||event.which||0)+'\nComandă: '+(action||'fără asociere')+'\nRepetare: '+(event.repeat?'da':'nu')+'\nStare: diagnostic local';
                if(action||event.key==='Unidentified')consume(event);
                return;
            }
            if(action==='back'){
                if(event.repeat)return;
                if(handleBack()){consume(event);return;}
                if(event.key!=='Escape' && doc.querySelector('#profiles:not([hidden])')&&active){
                    consume(event);
                    var escape=new win.KeyboardEvent('keydown',{key:'Escape',code:'Escape',bubbles:true,cancelable:true});
                    escape.__atvTranslated=true;active.dispatchEvent(escape);
                }
                return;
            }
            if(media.indexOf(action)>=0){
                if(!directStage(doc)||doc.querySelector('dialog[open],#profiles:not([hidden])'))return;
                var seek=action==='forward'||action==='rewind', now=Date.now();
                if(event.repeat&&(!seek||now-lastSeek<250)){consume(event);return;}
                if(handleMedia(doc,action)){if(seek)lastSeek=now;consume(event);}
                return;
            }
            if(!action || editable(active))return;
            if(action==='ok'&&event.key!=='Enter'){
                if(active&&active.matches('button:not(:disabled),a[href],summary,[role=button]')){
                    consume(event);if(!event.repeat)active.click();
                }
                return;
            }
            var arrows={up:'ArrowUp',down:'ArrowDown',left:'ArrowLeft',right:'ArrowRight'};
            var standard=arrows[action];
            if(standard&&event.key!==standard&&active){
                consume(event);
                var translated=new win.KeyboardEvent('keydown',{key:standard,code:standard,bubbles:true,cancelable:true,repeat:!!event.repeat});
                translated.__atvTranslated=true;active.dispatchEvent(translated);
            }
        }
        win.addEventListener('keydown',keydown,true);
        refreshRegistrations();
    }
    return {command:command,platform:platform,directStage:directStage,handleMedia:handleMedia,install:install};
});
