package com.phoneproof.app.web;

/**
 * Self-contained HTML5/CSS/JS diagnostic page served offline over local hotspot / Wi-Fi.
 * Zero CDN dependencies, zero external requests, zero APK install, zero Developer Mode.
 * Honestly discloses browser HTTP Secure Context limits (no fake camera/mic/battery-health claims).
 */
final class LocalWebDiagnosticHtml {
    private LocalWebDiagnosticHtml() {
    }

    static String buildPage(String token) {
        return "<!doctype html><html lang='en'><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no'>"
                + "<title>PhoneProof Target Self-Test</title>"
                + "<style>"
                + "*{box-sizing:border-box;font-family:system-ui,-apple-system,sans-serif}"
                + "body{margin:0;background:#0B0F17;color:#F1F5F9;padding:14px;padding-bottom:84px}"
                + "h1{font-size:20px;margin:0 0 4px;color:#2DD4BF}h2{font-size:14px;margin:0 0 8px;color:#99F6E4;text-transform:uppercase;letter-spacing:.4px}"
                + ".sub{font-size:12px;color:#94A3B8;margin-bottom:14px}"
                + ".card{background:#121826;border:1px solid #25324A;border-radius:14px;padding:14px;margin-bottom:12px}"
                + ".warn{background:#33240C;border-color:#F59E0B66;color:#FCD34D;font-size:12px;line-height:1.4}"
                + ".kv{font-family:ui-monospace,monospace;font-size:12px;color:#CBD5E1;line-height:1.6}"
                + "button{border:0;border-radius:10px;padding:10px 12px;font-weight:600;font-size:13px;cursor:pointer}"
                + ".btnP{background:#2DD4BF;color:#042F2E;width:100%}.btnT{background:#192234;color:#F1F5F9;border:1px solid #344666}"
                + ".row{display:flex;gap:8px;flex-wrap:wrap;margin-top:8px}"
                + ".st button{flex:1;padding:8px 6px;font-size:12px;background:#192234;color:#94A3B8;border:1px solid #25324A}"
                + ".st button.PASS{background:#0F2D1D;color:#22C55E;border-color:#22C55E}"
                + ".st button.WARNING{background:#33240C;color:#F59E0B;border-color:#F59E0B}"
                + ".st button.FAIL{background:#36161B;color:#EF4444;border-color:#EF4444}"
                + ".st button.UNAVAILABLE{background:#1E293B;color:#CBD5E1;border-color:#64748B}"
                + ".note{font-size:11px;color:#94A3B8;margin-top:6px;line-height:1.35}"
                + ".bar{position:fixed;bottom:0;left:0;right:0;background:#121826;border-top:1px solid #25324A;padding:10px 14px}"
                + "#overlay{display:none;position:fixed;inset:0;z-index:99;touch-action:none}"
                + "#dispHint{position:fixed;bottom:18px;left:16px;right:16px;background:#000b;color:#fff;padding:10px;border-radius:12px;text-align:center;font-size:12px}"
                + "#touchGrid{display:grid;grid-template-columns:repeat(5,1fr);grid-template-rows:repeat(8,1fr);width:100%;height:100%;gap:2px;background:#0B0F17}"
                + ".cell{background:#192234;border-radius:4px}.cell.hit{background:#22C55E}"
                + "#touchHud{position:fixed;top:12px;left:12px;right:12px;background:#000c;color:#fff;padding:8px 12px;border-radius:10px;font-size:12px;display:flex;justify-content:space-between;align-items:center}"
                + "#status{font-size:12px;margin-top:6px;text-align:center;color:#2DD4BF}"
                + "input,textarea{width:100%;margin-top:6px;background:#0B0F17;color:#F1F5F9;border:1px solid #25324A;border-radius:8px;padding:8px;font-size:13px}"
                + "</style></head><body>"
                + "<h1>PhoneProof Self-Test</h1>"
                + "<div class='sub'>Offline Target Browser Diagnostic • Zero Developer Mode • Zero App Install</div>"
                + "<div class='card warn'>No Developer Options needed — your UPI &amp; banking apps stay untouched. Note: over plain local HTTP, Chrome/Safari blocks live Camera, Mic, and battery health %, so those checks use honest manual confirmation below.</div>"
                + "<div class='card'><h2>1. Live Device Readout (From This Phone)</h2><div id='hwInfo' class='kv'>Collecting...</div>"
                + "<input id='deviceLabel' placeholder='Optional model label (e.g. Redmi Note 13)'></div>"

                + "<div class='card'><h2>2. Live Screen Test (This Display)</h2>"
                + "<button class='btnT' onclick='openDisplay()'>Launch 8-Pattern Fullscreen Test</button>"
                + "<div class='note'>Inspect Black, White, R, G, B, 50% Grey, Gradient, and Grid for dead pixels, tint, backlight bleed, or burn-in.</div>"
                + statusButtons("dsp_uniformity", "Display Uniformity / Pixels")
                + statusButtons("dsp_burn_in", "Burn-In / Image Retention")
                + "</div>"

                + "<div class='card'><h2>3. Live Touchscreen &amp; Multi-Touch</h2>"
                + "<button class='btnT' onclick='openTouch()'>Launch 5×8 Touch Dead-Zone Grid</button>"
                + "<div id='touchStat' class='note'>Not run yet.</div>"
                + statusButtons("tch_zones", "Edges & Dead-Zone Tracking")
                + statusButtons("tch_multitouch", "Multi-Touch / Gestures")
                + "</div>"

                + "<div class='card'><h2>4. Live Speaker Test (This Phone)</h2>"
                + "<div class='row'>"
                + "<button class='btnT' onclick='playTone(250,0)'>250Hz Stereo</button>"
                + "<button class='btnT' onclick='playTone(1000,-1)'>1kHz Left</button>"
                + "<button class='btnT' onclick='playTone(1000,1)'>1kHz Right</button>"
                + "<button class='btnT' onclick='playTone(4000,0)'>4kHz Stereo</button>"
                + "<button class='btnT' onclick='stopTone()'>Stop</button>"
                + "</div>"
                + statusButtons("aud_speaker", "Speaker & Earpiece")
                + statusButtons("aud_microphone", "Microphone (test with Voice Recorder)")
                + "</div>"

                + "<div class='card'><h2>5. Vibration Motor</h2>"
                + "<button class='btnT' onclick='testVibe()'>Trigger Vibration Pulse</button>"
                + "<div class='note' id='vibeNote'>Some browsers (e.g. iOS Safari) do not expose navigator.vibrate.</div>"
                + statusButtons("fnc_buttons_vibe", "Buttons & Vibration")
                + "</div>"

                + "<div class='card'><h2>6. Guided Checks (Manual Confirm)</h2>"
                + statusButtons("bat_charging_obs", "Battery / Charging Observation")
                + statusButtons("cam_rear", "Rear Camera, AF & Flash")
                + statusButtons("cam_front_video", "Front Camera & Video")
                + statusButtons("sns_rotation_proximity", "Auto-Rotate & Proximity")
                + statusButtons("con_network_sim_gps", "SIM / Cellular / GPS")
                + statusButtons("phy_glass_frame", "Display, Back Glass & Frame")
                + statusButtons("phy_ports_lenses_tray", "Lenses, Port & SIM Tray")
                + statusButtons("phy_opening_liquid", "Prior Opening / Liquid Signs")
                + statusButtons("fnc_biometrics", "Fingerprint / Face Unlock")
                + statusButtons("fnc_nfc_wireless", "NFC / Wireless Charging")
                + "<textarea id='notes' rows='2' placeholder='Optional technician observations...'></textarea>"
                + "</div>"

                + "<div id='overlay'></div>"
                + "<div class='bar'><button class='btnP' onclick='submitResults()'>Send Results to PhoneProof</button><div id='status'></div></div>"

                + "<script>"
                + "const TOKEN='" + token + "';"
                + "const results={};"
                + "let actx=null,osc=null,pIdx=0,maxTouch=0,touchPct=0;"
                + "const patterns=["
                + "{n:'Black',bg:'#000'},{n:'White',bg:'#fff'},{n:'Red',bg:'#f00'},{n:'Green',bg:'#0f0'},"
                + "{n:'Blue',bg:'#00f'},{n:'50% Grey',bg:'#808080'},"
                + "{n:'Gradient',bg:'linear-gradient(90deg,#000,#fff)'},"
                + "{n:'Grid',bg:'repeating-linear-gradient(0deg,#334 0 1px,#000 1px 32px),repeating-linear-gradient(90deg,#334 0 1px,#000 1px 32px)'}];"
                + "function setSt(id,st,btn){"
                + "results[id]=st;"
                + "const p=btn.parentElement;Array.from(p.children).forEach(b=>b.className='');btn.className=st;"
                + "}"
                + "const dpr=window.devicePixelRatio||1;"
                + "const info={"
                + "ua:navigator.userAgent,"
                + "platform:navigator.platform||'',"
                + "screenW:window.screen.width,screenH:window.screen.height,dpr:dpr,"
                + "physW:Math.round(window.screen.width*dpr),physH:Math.round(window.screen.height*dpr),"
                + "cpuCores:navigator.hardwareConcurrency||0,"
                + "maxTouchPoints:navigator.maxTouchPoints||0,"
                + "deviceMemoryGB:(navigator.deviceMemory||null),"
                + "batteryText:'Unavailable over HTTP (check Settings > Battery)'"
                + "};"
                + "function renderInfo(){"
                + "document.getElementById('hwInfo').innerText="
                + "'Display: '+info.physW+'x'+info.physH+' px ('+info.screenW+'x'+info.screenH+' @ '+info.dpr+'x)\\n'+"
                + "'CPU Cores: '+(info.cpuCores||'Unavailable')+'\\n'+"
                + "'Max Touch Points: '+info.maxTouchPoints+'\\n'+"
                + "'RAM (approx): '+(info.deviceMemoryGB?info.deviceMemoryGB+' GB (browser cap)':'Unavailable on HTTP/browser')+'\\n'+"
                + "'Battery: '+info.batteryText+'\\n'+"
                + "'Browser: '+info.ua;"
                + "}"
                + "renderInfo();"
                + "if(navigator.getBattery){navigator.getBattery().then(b=>{"
                + "info.batteryText=Math.round(b.level*100)+'% '+(b.charging?'(Charging)':'(Discharging)');renderInfo();"
                + "}).catch(()=>{});}"
                + "function openDisplay(){"
                + "pIdx=0;const ov=document.getElementById('overlay');ov.style.display='block';"
                + "function draw(){const p=patterns[pIdx];ov.style.background=p.bg;"
                + "ov.innerHTML=\"<div id='dispHint'>\"+(pIdx+1)+\"/\"+patterns.length+\": \"+p.n+\" — Tap to cycle • <b onclick='event.stopPropagation();closeOv()'>CLOSE</b></div>\";}"
                + "ov.onclick=()=>{pIdx=(pIdx+1)%patterns.length;draw();};draw();"
                + "if(ov.requestFullscreen){ov.requestFullscreen().catch(()=>{});}"
                + "}"
                + "function closeOv(){"
                + "const ov=document.getElementById('overlay');ov.style.display='none';ov.onclick=null;ov.innerHTML='';"
                + "if(document.fullscreenElement){document.exitFullscreen().catch(()=>{});}"
                + "}"
                + "function openTouch(){"
                + "const ov=document.getElementById('overlay');ov.style.display='block';ov.onclick=null;"
                + "ov.style.background='#0B0F17';maxTouch=0;"
                + "let html=\"<div id='touchGrid'>\";for(let i=0;i<40;i++)html+=\"<div class='cell' data-i='\"+i+\"'></div>\";html+=\"</div>\";"
                + "html+=\"<div id='touchHud'><span id='tTxt'>Touch & drag all 40 tiles</span><button class='btnT' onclick='closeOv()'>Done</button></div>\";"
                + "ov.innerHTML=html;"
                + "const grid=document.getElementById('touchGrid');const hits=new Set();"
                + "function mark(e){"
                + "if(e.touches.length>maxTouch)maxTouch=e.touches.length;"
                + "for(const t of e.touches){const el=document.elementFromPoint(t.clientX,t.clientY);"
                + "if(el&&el.classList.contains('cell')){hits.add(el.dataset.i);el.classList.add('hit');}}"
                + "touchPct=Math.round((hits.size/40)*100);"
                + "document.getElementById('tTxt').innerText='Coverage: '+touchPct+'% ('+hits.size+'/40) • Max fingers: '+maxTouch;"
                + "document.getElementById('touchStat').innerText='Last run: '+touchPct+'% covered, max '+maxTouch+' simultaneous touch(es).';"
                + "e.preventDefault();}"
                + "grid.addEventListener('touchstart',mark,{passive:false});"
                + "grid.addEventListener('touchmove',mark,{passive:false});"
                + "if(ov.requestFullscreen){ov.requestFullscreen().catch(()=>{});}"
                + "}"
                + "function stopTone(){try{if(osc){osc.stop();osc.disconnect();osc=null;}}catch(e){}}"
                + "function playTone(hz,pan){"
                + "stopTone();"
                + "const AC=window.AudioContext||window.webkitAudioContext;"
                + "if(!AC){alert('Web Audio unsupported');return;}"
                + "if(!actx)actx=new AC();"
                + "osc=actx.createOscillator();const gain=actx.createGain();gain.gain.value=0.2;"
                + "osc.type='sine';osc.frequency.value=hz;"
                + "if(actx.createStereoPanner){const p=actx.createStereoPanner();p.pan.value=pan;osc.connect(gain);gain.connect(p);p.connect(actx.destination);}"
                + "else{osc.connect(gain);gain.connect(actx.destination);}osc.start();"
                + "}"
                + "function testVibe(){"
                + "const ok=navigator.vibrate?navigator.vibrate([200,100,200]):false;"
                + "document.getElementById('vibeNote').innerText=ok?'Vibration triggered! Confirm feel below.':'Vibration API unavailable on this browser — test manually.';"
                + "}"
                + "async function submitResults(){"
                + "stopTone();const st=document.getElementById('status');st.innerText='Sending...';"
                + "const payload={deviceLabel:document.getElementById('deviceLabel').value.trim(),"
                + "info:info,touchCoveragePct:touchPct,maxTouchPointsSeen:maxTouch,"
                + "notes:document.getElementById('notes').value.trim(),results:results};"
                + "try{const r=await fetch('/t/'+TOKEN+'/submit',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(payload)});"
                + "if(r.ok){st.innerText='Sent to PhoneProof controller! You can close this tab.';}"
                + "else{st.innerText='Error HTTP '+r.status;}}"
                + "catch(e){st.innerText='Send failed: '+e;}"
                + "}"
                + "</script></body></html>";
    }

    private static String statusButtons(String testId, String label) {
        return "<div style='margin-top:8px'><div style='font-size:12px;color:#E2E8F0'>" + label + "</div>"
                + "<div class='row st'>"
                + "<button type='button' onclick=\"setSt('" + testId + "','PASS',this)\">PASS</button>"
                + "<button type='button' onclick=\"setSt('" + testId + "','WARNING',this)\">WARN</button>"
                + "<button type='button' onclick=\"setSt('" + testId + "','FAIL',this)\">FAIL</button>"
                + "<button type='button' onclick=\"setSt('" + testId + "','UNAVAILABLE',this)\">N/A</button>"
                + "</div></div>";
    }
}
