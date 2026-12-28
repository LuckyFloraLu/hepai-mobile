const $=s=>document.querySelector(s),all=s=>Array.from(document.querySelectorAll(s))
const paths={
plus:'M5 12h14M12 5v14',back:'M15 5l-7 7 7 7',next:'M9 6l6 6-6 6',close:'M6 6l12 12M6 18L18 6',swap:'M3 8h17l-5-5M21 16H4l5 5',down:'M6 9l6 6 6-6',reset:'M3 5v6h6M3 11a9 9 0 1 1 1 6',lock:'M12 2l8 3v6q0 7-8 11-8-4-8-11V5zM8 11l3 3 5-5',check:'M4 12l5 5L20 6',play:'M6 4L20 12 6 20Z',pause:'M6 5h3v14H6zM15 5h3v14h-3z',demo:'M22 12a10 10 0 1 1-20 0 10 10 0 1 1 20 0M10 8l6 4-6 4z',spark:'M10 4Q9 13 2 14q7 1 8 8 1-7 8-8-7-1-8-10M18 2q0 4-4 5 4 0 4 4 0-4 4-4-4-1-4-5Z',music:'M9 17V5l11-2v12M9 17a3.5 3 0 1 1-7 0 3.5 3 0 1 1 7 0M20 15a3.5 3 0 1 1-7 0 3.5 3 0 1 1 7 0M9 9l11-2',wave:'M3 10v4m4-8v12m5-16v20m5-15v10m4-8v6',tune:'M3 7h4m6 0h8M3 17h8m6 0h4M13 7a3 3 0 1 1-6 0 3 3 0 1 1 6 0M17 17a3 3 0 1 1-6 0 3 3 0 1 1 6 0',compare:'M9 4H4a1 1 0 0 0-1 1v14a1 1 0 0 0 1 1h5m6 0h5a1 1 0 0 0 1-1V5a1 1 0 0 0-1-1h-5M12 2v20',info:'M22 12a10 10 0 1 1-20 0 10 10 0 1 1 20 0M12 11v5M12 7v.5',save:'M12 2v13M6 10l6 6 6-6M3 16v5h18v-5',expand:'M9 3H3v6m12-6h6v6M3 15v6h6m6 0h6v-6',sound:'M3 9v6h4l5 5V4L7 9zM16 8q4 4 0 8M19 5q7 7 0 14',mute:'M3 9v6h4l5 5V4L7 9zM16 9l6 6m0-6-6 6',share:'M12 16V2M7 7l5-5 5 5M6 10H3v11h18V10h-3',home:'M2 11L12 2l10 9M5 9v12h5v-7h4v7h5V9'}
const icon=(key,w=21)=>`<svg width="${w}" height="${w}" viewBox="0 0 24 24" fill="${['play','pause'].includes(key)?'currentColor':'none'}" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="${paths[key]}"/></svg>`
const mark='<svg class="mark" width="32" height="32" viewBox="0 0 36 36" fill="currentColor"><path d="M1 22 11 5h8L8 24q-3 5-7 1zM9 31 24 5h8l-6 10h8L24 32h-8l6-10h-1l-5 9z"/></svg>'
const brand=`<div class="brand"><span class="lime">${mark}</span>合拍</div>`
const btn=(a,t,c='',extra='')=>`<button class="${c}" data-a="${a}" ${extra}>${t}</button>`
const ib=(a,k,label)=>btn(a,icon(k),'icon',`aria-label="${label}"`)
const primary=(a,t)=>btn(a,t,'primary')
const action=(a,t,extra='')=>btn(a,t,'action',extra)
const secondary=(a,t)=>btn(a,t,'secondary')
const actions=(left,right='')=>`<footer class="actions">${left}${right}</footer>`
const bar=(title,back='home',end='')=>`<header class="bar">${ib(back,'back','返回')}<h3>${title}</h3>${end||'<span></span>'}</header>`
const clamp=(n,a,b)=>Math.min(b,Math.max(n,a)),clock=n=>'00:'+String(Math.floor(n)).padStart(2,'0')
const asset=id=>id[0]==='p'?'practice':'reference'
const defaults=()=>({ids:['r18','p19'],ranges:[[0,20],[0,20]],mode:0,mirror:0,fps:10,speed:20,source:0,volume:65,quality:1})
let state=defaults(),screen='home',modal='',slots=[],target=0,playing=false,compare=false,before=false,muted=true,swapped=false,position=0,raf,tick=0,timer,progress=0,notice,settings,offset=0,advanced=false
let recent=[]
try{recent=JSON.parse(localStorage.getItem('hp-v1')||'[]')}catch{}
const scenes=[
['home','首页','从一支舞开始','点「开始合拍」选择视频，或用「体验示例」直接进入片段确认。'],
['import','选择视频','分清两段素材','试试先选示范，再选自己的视频。选反了可以直接交换。'],
['edit','确认片段','自由调整示范小窗','拖动小窗移动位置，拉左下角或双指缩放。单击交换画面，双击恢复默认大小和位置。'],
['align','智能对齐','等待时也能退出','试试取消、保留片段，或模拟动作识别不完整的情况。'],
['result','效果对比','切换前后效果','长按大画面查看原片，松开恢复。点「对比」可并排看示范和成片。'],
['export','保存作品','选择导出规格','检查画幅和清晰度，试试中途取消后继续导出。'],
['done','再练一次','沿用这次示范','保留示范与设置，只换自己的视频，就能开始下一次练习。']]
function guide(){
 const n=({library:0,render:5})[screen]??scenes.findIndex(x=>x[0]===screen)
 $('#nav').innerHTML=brand+'<div class="overline">移动端交互原型　/　01</div><nav>'+scenes.map(([k,t],i)=>btn('go-'+k,'<span>0'+(i+1)+'</span>'+t,i===n?'active':'')).join('')+'</nav>'+btn('home',icon('reset',17)+'回到首页','alt')
 $('#tips').innerHTML='<div class="overline">体验提示　0'+(n+1)+' / 07</div><h2>'+scenes[n][2]+'</h2><p>'+scenes[n][3]+'</p>'+(n===3?btn('fail','模拟识别异常 '+icon('next',15),'alt'):'')+'<hr><footer>使用内置的 20 秒视频演示。对齐、导出和分享为模拟操作，草稿仅保存在当前浏览器。</footer>'
}
function size(){document.body.style.setProperty('--scale',Math.min(1.08,(innerHeight-58)/844,(innerWidth-50)/390))}
size();addEventListener('resize',size)
function toast(s){clearTimeout(notice);$('#toast').textContent=s;notice=setTimeout(()=>$('#toast').textContent='',2100)}
function remember(done=false){
 recent=[{state:structuredClone(state),done},...recent.filter(x=>x.done)].slice(0,6)
 try{localStorage.setItem('hp-v1',JSON.stringify(recent))}catch{}
}
function works(){
 const works=[...recent,{state:defaults(),done:false,title:'舞室练习',when:'今天  14:32'},{state:{...defaults(),ids:['r1','p1']},done:true,title:'地板动作练习',when:'昨天  18:16'},{state:{...defaults(),ids:['r17','p16']},done:true,title:'副歌练习',when:'12 月 24 日'}]
 return works.filter(x=>!recent.length||!x.title||x.done)
}
function list(limit=10){
 return works().slice(0,limit).map(({state:s,done,title,when},i)=>btn('work-'+i,`<img src="assets/${s.ids[1]}.jpg"><div class="grow"><strong>${title||'我的跟跳'}</strong><small>${when||(done?'刚刚保存':'本机草稿')}　·　${clock(s.ranges[0][1]-s.ranges[0][0])}</small></div><span class="chip ${done?'':'on'}">${done?'已对齐':'继续'}</span>`,'work')).join('')
}
function home(){return `<div class="page home scroll"><div class="between homeTop">${brand}<div class="local">${icon('lock',15)}本机处理</div></div>
<div class="headline"><h1>跟上每一拍</h1><p>选两段视频，自动对齐动作节奏</p>${primary('new',icon('plus',23)+'开始合拍')}${btn('demo',icon('demo',18)+'体验示例','wide example')}</div>
<div class="recent"><div class="between"><h2>最近练习</h2>${btn('library','查看全部'+icon('next',16),'more')}</div>${list(2)}</div></div>`}
function close(){modal='';$('#overlay').innerHTML='';if(['align','render'].includes(screen))tick=performance.now()}
function sheet(key,title,body,footer='',back='close'){
 const same=key===modal
 const scrollTop=same?$('.sheetBody').scrollTop:0
 pause();clearTimeout(notice);$('#toast').textContent='';modal=key
 $('#overlay').innerHTML=`<button style="flex:1" data-a="${back}" aria-label="收起"></button>
 <section class="sheet${same?' continuing':''}">
  <div class="grab"></div>
  <div class="title"><h2>${title}</h2>${ib(back,'close','关闭')}</div>
  <div class="sheetBody scroll">${body}</div>
  ${footer}
 </section>`
 $('.sheetBody').scrollTop=scrollTop
}
function importer(){
 let copy=slots.map((id,i)=>btn('pick-'+i,(id?`<img class="thumb" src="assets/${id}.jpg">`:'<span class="thumb">'+icon('plus',26)+'</span>')+`<div class="grow"><strong>${i?'我的视频':'示范视频'}</strong><small>${id?'00:20　·　竖屏':i?'自动调整我的动作节奏':'以这段的节奏为准'}</small></div><span class="link">${id?'更换':'选择'}</span>`,'slot'))
 const ready=slots.every(Boolean)
 const left=ready?secondary('swap',icon('swap',17)+'交换视频'):
  !slots[0]?secondary('reuse',icon('reset',16)+'用上次示范'):'<small>还差我的视频</small>'
 const next=screen==='edit'?'应用更换':'确认片段'+icon('next',16)
 sheet('import',screen==='edit'?'更换视频':screen==='done'?'再练一次':'选择视频',
  copy.join('<div class="slotGap"></div>')+
  `<div class="note row">${icon('info',16)}${screen==='done'?'已沿用示范片段和对齐设置':'建议选同一段舞，尽量保持全身入画。'}</div>`,
  actions(left, action('ready',next,ready?'':'disabled')))
}
function picker(i){
 target=i
 const picks=i?['p19','p18','p16','p13','p4','p1']:['r18','r17','r1','r10']
 sheet('picker',i?'选择我的视频':'选择示范视频','<p>示例相册 · 同一视频的不同封面</p><div class="grid">'+picks.map(id=>btn('choose-'+id,`<img src="assets/${id}.jpg"><span>00:20</span>`)).join('')+'</div>',actions(secondary('return',icon('back',16)+'返回选片')),'return')
}
function slide(id,value,min,max,step=1){
 return `<input type="range" id="${id}" aria-label="${({seek:'播放进度',vol:'音量',speed:'速度范围',shift:'偏移'})[id]}" min="${min}" max="${max}" step="${step}" value="${value}" style="--v:${100*(value-min)/(max-min)}%">`
}
function tracks(){return state.ids.map((id,i)=>`<div class="track" style="--tone:var(--${i?'lime':'violet'})"><div class="between"><b>${i?'我的视频':'示范视频'}</b><small class="num"></small></div><div class="film" data-idx="${i}" style="background-image:url(assets/${asset(id)}-strip.jpg)"><div class="selection"><div class="handle" data-end="0"></div><div class="handle" data-end="1"></div></div><i class="cursor"></i></div></div>`).join('')}
function syncTracks(){
 all('.track').forEach((el,i)=>{
 const [a,b]=state.ranges[i]
 el.querySelector('small').textContent=a.toFixed(1)+' – '+b.toFixed(1)+' s'
 Object.assign(el.querySelector('.selection').style,{left:a*5+'%',right:(20-b)*5+'%'})
 el.querySelector('.cursor').style.left=(a+position*(b-a))*5+'%'
 })
}
const duration=()=>state.ranges[0][1]-state.ranges[0][0]
function viewer(){
 const out=screen==='result'
 const tool=(a,k,t,on=false)=>btn(a,icon(k,21)+t,on?'lime':'')
 const layer=(i,small)=>`<div class="layer ${small?'float':''}" data-layer="${i}"><video muted playsinline preload="auto" src="assets/${asset(state.ids[i])}-20s.mp4"></video>${i&&out?'<video muted playsinline preload="auto" src="assets/result-20s.mp4"></video>':''}<label></label></div>`
 return `<div class="page scroll ${out?'result':''}">${bar(out?'合拍效果':'确认片段',out?'edit':'leave',out?btn('home',icon('home',21),'icon','aria-label="首页"'):btn('replace','更换视频','link'))}
 <div class="viewer ${compare?'side':''}">${compare?layer(0,false)+layer(1,false):layer(swapped?0:1,false)+layer(swapped?1:0,true)}</div>
 <audio preload="auto"></audio><div class="player num">${ib('play','play','播放或暂停')}<span id="now"></span>${slide('seek',position,0,1,0.001)}<span id="len" class="muted"></span>${ib('sound',muted?'mute':'sound','切换声音')}</div>
 ${out?'<div class="tabs">'+btn('before','原片')+btn('after','对齐后')+'</div>':''}
 <div class="trim">${out?'':tracks()}
 <div class="tools">${out?
 tool('compare','compare',compare?'小窗':'对比',compare)+tool('music','music','配乐')+tool('edit','tune','调整')+tool('detail','info','详情')+action('export',icon('save',17)+'保存','aria-label="保存到相册"'):
 tool('audio','wave','音频辅助')+tool('options','tune','对齐设置')+action('align',icon('spark',18)+'智能对齐')}</div></div></div>`
}
function audioSrc(){
 const a=$('audio');if(!a)return
 const ref=screen==='result'?state.source===0:false
 const file=screen==='result'&&!ref&&!before?'result':asset(state.ids[ref?0:1])
 if(a.dataset.src!==file){a.src='assets/'+file+'-audio.m4a';a.dataset.src=file}
 a.dataset.i=ref?0:1;a.volume=state.volume/100;a.muted=muted||screen==='result'&&state.source===2
 $('[data-a="sound"]').innerHTML=icon(a.muted?'mute':'sound')
}
function showBefore(v){
 before=v
 all('.layer').forEach(l=>{
 const i=+l.dataset.layer
 l.querySelector('label').textContent=i?(screen==='result'?before?'原片':'对齐后':'我的视频'):'示范'
 l.querySelectorAll('video').forEach((video,j)=>video.style.visibility=(i&&screen==='result'?(before?0:1):0)===j?'visible':'hidden')
 })
 all('.tabs button').forEach((e,i)=>e.classList.toggle('on',i===+!before))
 audioSrc();sync(true);if(playing)$('audio').play().catch(()=>{})
}
function sync(force=false){
 if(!$('#seek'))return
 const t=duration()
 all('video,audio').forEach(e=>{
 const i=+(e.parentElement.dataset.layer||e.dataset.i||0)
 let [a,b]=state.ranges[i]
 const time=a+position*(b-a)
 e.playbackRate=clamp((b-a)/t,.25,4)
 if(force||Math.abs(e.currentTime-time)>.18)e.currentTime=clamp(time,a,b-.01)
 })
 $('#seek').value=position;$('#seek').style.setProperty('--v',position*100+'%')
 $('#now').textContent=clock(t*position);$('#len').textContent=clock(t);syncTracks()
}
function pause(){
 playing=false;cancelAnimationFrame(raf);all('video,audio').forEach(v=>v.pause())
 if($('[data-a="play"]'))$('[data-a="play"]').innerHTML=icon('play')
}
function play(){
 if(playing){pause();return}
 if(position>=.999)position=0
 playing=true;sync(true);all('video,audio').forEach(v=>v.play().catch(()=>{}));$('[data-a="play"]').innerHTML=icon('pause')
 let last=performance.now()
 function frame(now){if(!playing)return;position+=(now-last)/1000/duration();last=now
 if(position>=1){position=0;sync(true);all('video,audio').forEach(v=>v.play().catch(()=>{}))}
 sync();raf=requestAnimationFrame(frame)}
 raf=requestAnimationFrame(frame)
}
function choice(a,title,desc,on){
 return btn(a,'<span><b>'+title+'</b>'+(desc?'<small>'+desc+'</small>':'')+'</span>'+(on?icon('check',19):''),'choice'+(on?' on':''))
}
function group(key,values,selected){return '<div class="choices">'+values.map((v,i)=>btn(key+'-'+i,v,'choice'+(selected===i?' on':''))).join('')+'</div>'}
function options(){
 sheet('options','对齐设置','<div class="stack">'+choice('mode-0','自然流畅','减少突然变速，让动作更连贯',!settings.mode)+choice('mode-1','紧跟示范','更严格地贴合示范的动作时机',settings.mode)+btn('advanced','高级设置'+icon(advanced?'down':'next',17),'between wide more')+
 (advanced?'镜像方向'+group('mirror',['自动','同侧','镜像'],settings.mirror)+'采样率'+group('fps',['5 fps','10 fps','15 fps'],[5,10,15].indexOf(settings.fps))+(!settings.mode?'<div class="between">速度范围<small id="bounds">'+(100-settings.speed)+'% – '+(100+settings.speed)+'%</small></div>'+slide('speed',settings.speed,5,50,5):''):'')+'</div>',
  actions(secondary('resetOptions',icon('reset',16)+'恢复默认'),action('set','完成')))
}
function audioSheet(){
 const wave=i=>`<b>${i?'我的视频 · 可拖动':'示范视频 · 固定'}</b><div class="wave" ${i?'id="moving"':''}><img src="assets/${asset(state.ids[i])}-wave.svg"></div>`
 sheet('audio','音频辅助',wave(0)+wave(1)+'<div class="between">'+btn('minus','− 0.05s','chip')+'<b id="offset" class="num"></b>'+btn('plus','+ 0.05s','chip')+'</div>'+slide('shift',offset,-15,15,.05)+'<p id="overlap"></p><p>应用后会用重叠部分替换两个视频的选区。</p>',
  actions(secondary('zero',icon('reset',16)+'重置偏移'),action('apply','应用重叠区间')))
 updateOffset(offset)
}
function updateOffset(v){
 offset=Math.round(clamp(v,-15,15)*20)/20
 $('#moving img').style.transform='translateX('+offset*5+'%)'
 $('#offset').textContent=(offset>0?'+':'')+offset.toFixed(2)+' s'
 $('#overlap').textContent='重叠时长 '+(20-Math.abs(offset)).toFixed(2)+' 秒'
 $('#shift').value=offset;$('#shift').style.setProperty('--v',(offset+15)/.3+'%')
}
function music(){
 sheet('music','配乐','<div class="stack">'+['示范视频原声','我的视频原声','静音'].map((x,i)=>choice('src-'+i,x,'',i===settings.source)).join('')+
 (settings.source===2?'':'<div class="between section">音量<span id="volume">'+settings.volume+'%</span></div>'+slide('vol',settings.volume,0,100))+'</div>',
  actions(settings.source===2?'<small>视频将静音</small>':secondary('listen',icon('play',16)+'试听'),action('saveMusic','应用配乐')))
}
function summary(){
 sheet('detail','对齐详情','<div class="stack"><p>示例分析结果</p>'+[['对齐方式',state.mode?'紧跟示范':'自然流畅'],['片段时长',duration().toFixed(1)+' 秒'],['变速范围','0.80× – 1.21×'],['示范动作识别率','99%'],['我的动作识别率','98%']].map(([k,v])=>'<div class="between"><span class="muted">'+k+'</span><b>'+v+'</b></div>').join('')+
 '<div class="section">动作时间映射</div><svg width="100%" viewBox="0 0 340 125"><path d="M1 1V122H339 M1 41H339M1 82H339" fill="none" stroke="#fff2"/><path d="M1 120L339 2" stroke="#a8a8b0" stroke-dasharray="5 5"/><path d="M1 120C70 113 95 90 127 70S167 70 210 44S295 27 337 2" fill="none" stroke="#cefa56" stroke-width="3"/></svg><small>绿色为调整后，虚线为原速。识别率仅代表可识别的人体画面占比。</small></div>',actions('',secondary('close','返回预览')))
}
function process(exporting){
 const steps=exporting?['合成视频','混合音轨','保存到相册']:['识别示范动作','分析我的动作','匹配动作节奏','生成预览']
 return '<div class="page scroll"><div class="task center"><div class="grow"></div><div class="ring"><div class="num"></div></div><h2>'+(exporting?'正在导出作品':'正在对齐动作')+'</h2><p>'+(exporting?'请保持页面打开':'视频仅在本机处理')+'</p><div class="steps">'+steps.map(x=>'<div class="row"><span></span>'+x+'</div>').join('')+'</div><div class="grow"></div>'+secondary('stop',exporting?'取消导出':'取消对齐')+'</div></div>'
}
function run(){
 const exp=screen==='render';tick=performance.now();progress=0
 function draw(){
 if(modal)return
 let now=performance.now()
 progress+=(now-tick)/(exp?34:56);tick=now
 if(progress>=100){clearInterval(timer);if(exp)remember(true);openPage(exp?'done':'result');return}
 $('.ring').style.setProperty('--v',progress+'%');$('.ring div').textContent=Math.floor(progress)+'%'
 const steps=all('.steps .row')
 steps.forEach((el,i)=>{const phase=Math.floor(progress*steps.length/100)-i;el.className='row '+(phase<0?'muted':phase>0?'lime':'');el.firstChild.innerHTML=phase>0?icon('check',14):''})
 }
 draw();timer=setInterval(draw,70)
}
function done(){return `<div class="page done scroll"><div class="grow"></div><img class="cover" src="assets/${state.ids[1]}.jpg"><div class="success">${icon('check',25)}</div><h2>已保存到相册</h2><p>${['720p','1080p','4K'][state.quality]}　·　${clock(duration())}　·　模拟导出</p><div class="grow"></div>${actions(secondary('home',icon('home',17)+'首页')+secondary('share',icon('share',17)+'分享'),action('again',icon('reset',17)+'再练一次'))}</div>`}
function exportSheet(){
 sheet('export','保存到相册','<div class="row"><img class="thumb" src="assets/'+state.ids[1]+'.jpg"><div><h3>我的跟跳</h3><small>仅导出我的视频　·　'+clock(duration())+'　·　9:16</small></div></div><div class="stack section">清晰度'+group('quality',['720p','1080p','4K'],state.quality)+'<p>配乐　'+['示范视频原声','我的视频原声','静音'][state.source]+'</p><p>本次为模拟导出，不会写入相册。</p></div>',
  actions(secondary('backResult',icon('back',16)+'返回预览'),action('render',icon('save',17)+'开始导出')),'backResult')
}
function openPage(key,auto=true){
 resetPointers()
 clearTimeout(notice);$('#toast').textContent=''
 clearInterval(timer);pause();close();screen=key;guide()
 if(key!=='result'&&key!=='edit'){position=0;swapped=compare=before=false}
 if(key==='edit'){compare=before=false;if(auto)swapped=false}
 $('#screen').innerHTML=key==='home'||key==='import'?home():key==='library'?'<div class="page">'+bar('最近练习')+'<div class="padded scroll">'+list()+'</div></div>':key==='done'?done():['align','render'].includes(key)?process(key==='render'):viewer()
 if(key==='import'){slots=[null,null];importer()}

 if(['result','edit','export'].includes(key)){showBefore(before);mountWindow();if(auto&&key==='result'){play();if(!window.hintSeen){toast('长按画面看原片，松开看对齐后');window.hintSeen=true}}}
 if(['align','render'].includes(key))run()
}
function go(k){
 const pip=state.pip
 if(k==='export'){openPage('result',false);act('export');return}
 state=defaults();position=0;muted=true;compare=swapped=before=false
 if(k==='edit'||k==='result')state.pip=pip
 openPage(k)
}
function act(a){
 const [key,val]=a.split('-'),n=+val
 switch(key){
 case 'go':return go(val)
 case 'work':{const w=works()[n];state=structuredClone(w.state);return openPage(w.done?'result':'edit')}
 case 'new':return go('import')
 case 'home':if(screen==='result')remember(true);return openPage('home')
 case 'library':case 'edit':case 'render':case 'result':case 'done':return openPage(key)
 case 'leave':remember();openPage('home');return toast('练习已保存，可从首页继续')
 case 'demo':state=defaults();return go('edit')
 case 'return':return importer()
 case 'close':if(modal==='music'){$('audio').pause();audioSrc()}if(screen==='import')return openPage('home');return close()
 case 'again':slots=[state.ids[0],null];return importer()
 case 'replace':slots=state.ids.slice();return importer()
 case 'reuse':slots[0]=recent[0]?.state.ids[0]||'r18';return importer()
 case 'swap':slots.reverse();return importer()
 case 'pick':return picker(n)
 case 'choose':slots[target]=val;return importer()
 case 'ready':
 slots.forEach((id,i)=>{if(state.ids[i]!==id||screen==='done'&&i===1)state.ranges[i]=[0,20]})
 state.ids=slots.slice();position=0;remember();return openPage('edit')
 case 'play':return play()
 case 'sound':if(screen==='result'&&state.source===2)return act('music');muted=!muted;audioSrc();if(!muted&&!playing)play();return
 case 'audio':offset=0;return audioSheet()
 case 'minus':case 'plus':case 'zero':return updateOffset(key==='zero'?0:offset+(key==='plus'?.05:-.05))
 case 'apply':state.ranges=[[Math.max(0,offset),Math.min(20,20+offset)],[Math.max(0,-offset),Math.min(20,20-offset)]];position=0;openPage('edit');return toast('重叠区间已应用')
 case 'options':advanced=false;settings=structuredClone(state);return options()
 case 'advanced':advanced=!advanced;return options()
 case 'mode':case 'mirror':case 'fps':settings[key]=key==='fps'?[5,10,15][n]:n;return options()
 case 'resetOptions':{
  const {mode,mirror,fps,speed}=defaults()
  Object.assign(settings,{mode,mirror,fps,speed})
  return options()
 }
 case 'set':state=settings;return close()
 case 'align':remember();return openPage('align')
 case 'stop':{let exp=screen==='render';return sheet('stop',exp?'取消导出？':'取消对齐？','<p>'+(exp?'已生成的对齐效果会保留。':'已选片段和对齐设置会保留。')+'</p>',
  actions(secondary(exp?'result':'edit','确认取消'),action('close',exp?'继续导出':'继续对齐')))}
 case 'fail':return sheet('fail','部分动作没有识别到','<p>请确认两段视频是同一支舞，尽量选择全身入画的部分。</p>',
  actions(secondary('align',icon('reset',16)+'重试'),action('edit','重新选片段')))
 case 'before':case 'after':return showBefore(key==='before')
 case 'compare':compare=!compare;swapped=false;return openPage('result',playing)
 case 'music':settings=structuredClone(state);return music()
 case 'src':settings.source=n;return music()
 case 'listen':{const m=$('audio');if(!m.paused){m.pause();$('[data-a="listen"]').innerHTML=icon('play',16)+'试听';return}m.src='assets/'+asset(state.ids[settings.source])+'-audio.m4a';m.dataset.src='';m.volume=settings.volume/100;m.muted=false;const button=$('[data-a="listen"]')
 m.onended=()=>{button.innerHTML=icon('play',16)+'试听'}
 m.play().catch(()=>{button.innerHTML=icon('play',16)+'试听'});button.innerHTML=icon('pause',16)+'暂停';return}
 case 'saveMusic':state=settings;muted=state.source===2;close();return openPage('result')
 case 'detail':return summary()
 case 'export':guideExport();return exportSheet()
 case 'quality':state.quality=n;return exportSheet()
 case 'backResult':close();return guide()
 case 'share':return sheet('share','分享作品','<p>模拟系统分享，不会实际发送视频。</p>',actions(['微信好友','朋友圈','更多'].map(x=>secondary('shared',x)).join('')))
 case 'shared':close();return toast('已演示分享流程')
 }
}
function guideExport(){const last=screen;screen='export';guide();screen=last}
document.addEventListener('click',e=>{const b=e.target.closest('[data-a]');if(b&&!b.disabled)act(b.dataset.a)})
document.addEventListener('input',e=>{
 const el=e.target,v=+el.value;el.style.setProperty('--v',(v-el.min)/(el.max-el.min)*100+'%')
 if(el.id==='seek'){position=v;sync(true)}
 if(el.id==='shift')updateOffset(v)
 if(el.id==='speed'){settings.speed=v;$('#bounds').textContent=(100-v)+'% – '+(100+v)+'%'}
 if(el.id==='vol'){settings.volume=v;$('#volume').textContent=v+'%';$('audio').volume=v/100}
})
// Store the width as a fraction of the viewer, and position as a fraction
// of the remaining travel. A corner stays pinned when the toolbar changes.
const defaultPip = {width:.28, x:1, y:0}
const pipMargin = 10
const aspect = 9/16
let drag, hold, pendingTap
const touches = new Map()
const windowObserver = new ResizeObserver(()=>placeWindow())

function mountWindow(){
 const pip=$('.float')
 if(!pip)return
 pip.tabIndex=0
 pip.setAttribute('role','group')
 pip.setAttribute('aria-label','视频小窗，方向键移动，加减键缩放，回车交换，0 复位')
 pip.insertAdjacentHTML('beforeend',icon('swap',20)+
  '<div class="corner" title="拖动缩放，双击小窗复位"><svg width="26" height="26" viewBox="0 0 26 26" fill="none" stroke="white" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="M8 13v5h5m0-10h5v5M8 18 18 8"/></svg></div>')
 pip.onkeydown=e=>{
  const g=placeWindow(),step=12
  if(e.key==='Enter')swapWindow()
  else if(e.key==='0')resetWindow()
  else if(['+','=','-'].includes(e.key))scaleWindow(g,g.w+(e.key==='-'?-step:step))
  else if(e.key.startsWith('Arrow')){
   placeWindow(g.w,g.left+step*((e.key==='ArrowRight')-(e.key==='ArrowLeft')),g.top+step*((e.key==='ArrowDown')-(e.key==='ArrowUp')))
  }else return
  e.preventDefault()
 }
 windowObserver.observe($('.viewer'))
 placeWindow()
}
function placeWindow(requested,left,top){
 const pip=$('.float'),viewer=$('.viewer')
 if(!pip||!viewer)return
 const w0=viewer.clientWidth,h0=viewer.clientHeight, margin=pipMargin
 const layout=state.pip||defaultPip
 const max=Math.min(w0*.8,(h0-2*margin)*aspect)
 const w=Math.min(max,Math.max(w0*.2,requested??layout.width*w0)),h=w/aspect
 const dx=Math.max(0,w0-w-2*margin),dy=Math.max(0,h0-h-2*margin)
 left=clamp(left??margin+layout.x*dx,margin,margin+dx)
 top=clamp(top??margin+layout.y*dy,margin,margin+dy)
 if(requested!==undefined){
  state.pip={width:w/w0,x:dx>.01?(left-margin)/dx:layout.x,y:dy>.01?(top-margin)/dy:layout.y}
 }
 Object.assign(pip.style,{width:w+'px',height:h+'px',left:left+'px',top:top+'px'})
 return {w,h,left,top,max,min:w0*.2}
}
function scaleWindow(g,width){
 // Keep the top right still until the window reaches the viewer edge.
 const w=clamp(width,Math.min(g.min,g.max),g.max)
 placeWindow(w,g.left+g.w-w,g.top)
}
function swapWindow(){
 const pip=$('.float'),main=$('.layer:not(.float)')
 if(!pip||!main)return
 const focus=pip===document.activeElement
 pip.classList.remove('float')
 pip.removeAttribute('style')
 pip.removeAttribute('tabindex')
 pip.removeAttribute('role')
 pip.removeAttribute('aria-label')
 pip.onkeydown=null
 pip.querySelectorAll(':scope > svg,.corner').forEach(el=>el.remove())
 main.classList.add('float')
 swapped=!swapped
 mountWindow()
 if(focus)main.focus({preventScroll:true})
}
function resetWindow(){
 state.pip={...defaultPip}
 placeWindow()
}
function singleOrDoubleTap(e){
 if(pendingTap){
  const last=pendingTap
  clearTimeout(last.timer)
  pendingTap=null
  if(Math.hypot(last.x-e.clientX,last.y-e.clientY)<28){resetWindow();return}
  swapWindow()
 }
 pendingTap={x:e.clientX,y:e.clientY,timer:setTimeout(()=>{pendingTap=null;swapWindow()},285)}
}
function resetPointers(){
 clearTimeout(hold)
 clearTimeout(pendingTap?.timer)
 pendingTap=null
 touches.clear()
 drag=null
 windowObserver.disconnect()
}
function distance(){
 const [a,b]=touches.values()
 return Math.max(1,Math.hypot(a.x-b.x,a.y-b.y))
}
document.addEventListener('pointerdown',e=>{
 const el=e.target.closest('.film,.viewer,#moving')
 if(!el||e.button!==0)return
 const pip=e.target.closest('.float')
 if(drag){
  if(!drag.pip||drag.el!==el||touches.size>=2)return
  el.setPointerCapture(e.pointerId)
  touches.set(e.pointerId,{x:e.clientX,y:e.clientY})
  drag.distance=distance()
  drag.geometry=placeWindow()
  drag.moved=true
  drag.pip.classList.add('resizing')
  return
 }
 el.setPointerCapture(e.pointerId)
 drag={el,id:e.pointerId,x:e.clientX,y:e.clientY,rect:el.getBoundingClientRect(),prev:before,off:offset}
 if(pip){
  touches.set(e.pointerId,{x:e.clientX,y:e.clientY})
  drag.pip=pip
  drag.geometry=placeWindow()
  drag.corner=!!e.target.closest('.corner')
  if(drag.corner)pip.classList.add('resizing')
 }else if(el.matches('.viewer')){
  if(screen==='result')hold=setTimeout(()=>{if(drag){drag.held=true;showBefore(true)}},320)
 }else if(el.matches('.film')){
  pause();drag.end=e.target.dataset.end;move(e)
 }
})
function move(e){
 if(!drag)return
 const {el,x,y,pip,rect,off,end,geometry}=drag,dx=e.clientX-x,dy=e.clientY-y
 if(pip){
  if(!touches.has(e.pointerId))return
  touches.set(e.pointerId,{x:e.clientX,y:e.clientY})
  if(touches.size===2){
   scaleWindow(geometry,geometry.w*distance()/drag.distance)
   return
  }
  if(drag.distance||(!drag.moved&&Math.hypot(dx,dy)<4))return
  drag.moved=true
  const scale=el.clientWidth/rect.width
  if(drag.corner){
   const delta=Math.abs(dx)>Math.abs(dy*aspect)?-dx:dy*aspect
   scaleWindow(geometry,geometry.w+delta*scale)
  }else placeWindow(geometry.w,geometry.left+dx*scale,geometry.top+dy*scale)
  return
 }
 if(e.pointerId!==drag.id)return
 if(Math.hypot(dx,dy)>5)drag.moved=true
 if(el.id==='moving')updateOffset(off+20*dx/rect.width)
 else if(el.matches('.film')){
 const r=state.ranges[+el.dataset.idx],v=clamp(Math.round((e.clientX-rect.x)/rect.width*200)/10,0,20)
 if(end!==undefined){r[end]=+end?Math.max(v,r[0]+1):Math.min(v,r[1]-1);position=+end}
 else position=clamp((v-r[0])/(r[1]-r[0]),0,1)
 sync(true)
 }
}
document.addEventListener('pointermove',move)
function release(e){
 if(!drag)return
 if(drag.pip){
  if(!touches.delete(e.pointerId)||touches.size)return
  drag.pip.classList.remove('resizing')
  if(!drag.moved&&e.type==='pointerup')singleOrDoubleTap(e)
 }else{
  if(drag.id!==e.pointerId)return
  clearTimeout(hold)
  if(drag.held)showBefore(drag.prev)
  else if(!drag.moved&&drag.el.matches('.viewer')&&e.type==='pointerup')play()
 }
 drag=null
}
for(const event of ['pointerup','pointercancel','lostpointercapture'])document.addEventListener(event,release)

document.addEventListener('keydown',e=>{if(e.code==='Escape'){if(modal)$('#overlay button').click();else if(['align','render'].includes(screen))act('stop');else if(screen==='edit')act('leave');else openPage('home')}if(e.code==='Space'&&!modal&&$('#seek')&&e.target===document.body){e.preventDefault();play()}})
go('home')
