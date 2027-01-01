// Sample media are both 20 s. Store the common selection on the reference clock.
const sampleLength = 20
const minRange = .5
const stepTime = t => Math.round(t * 20) / 20
const stamp = t => {
  const value = Math.round(Math.abs(t) * 100)
  return (t < 0 ? '−' : '') + clock(value / 100) + '.' + String(value % 100).padStart(2, '0')
}
const signedTime = t => (t > 0 ? '+' : t < 0 ? '−' : '') + Math.abs(t).toFixed(2) + ' s'
const commonLimits = offset => [Math.max(0, offset), Math.min(sampleLength, sampleLength + offset)]
const selectionLength = () => state.ranges[0][1] - state.ranges[0][0]

function setSelection(start, end, offset = state.offset) {
  const [low, high] = commonLimits(offset)
  const a = clamp(stepTime(start), low, high - minRange)
  const b = clamp(stepTime(end), a + minRange, high)
  state.offset = offset
  state.ranges = [[a, b], [a - offset, b - offset]]
}

function initialEditor() {
  return {time: 10, span: 24, mode: 'trim', lane: 1, waves: false, loop: false, undo: [], redo: []}
}
let editor = initialEditor()

function timelineMarkup() {
  const track = (id, i) => `
    <div class="lane" data-lane="${i}">
      <div class="clip">
        <div class="pictures" style="--strip:url(assets/${asset(id)}-strip.jpg)"></div>
        <img class="waveform" alt="" draggable="false" src="assets/${asset(id)}-wave.svg">
      </div>
    </div>`
  const label = (i, name) => btn('lane-'+i,
    `<span>${name}</span>${icon('lock',13)}`, 'lane-label', `aria-label="移动${name}轨"`)
  const grip = (side, name) => `<div class="grip ${side}" data-grip="${side}" role="slider"
    tabindex="0" aria-label="选区${name}" title="拖动调整${name}，方向键微调"><i></i></div>`
  return `<section class="timeline num" aria-label="对齐时间轴">
    <div class="editor-head">
      <div class="mode-switch">
        ${btn('modeTrim',icon('interval',16)+'选区')}
        ${btn('modeMove',icon('move',16)+'移轨')}
      </div>
      <div class="zoom-controls">
        ${ib('zoomOut','minus','缩小时间轴')}
        ${btn('fit','','zoom-value','title="缩放至选区" aria-label="缩放至选区"')}
        ${ib('zoomIn','plus','放大时间轴')}
      </div>
    </div>
    <div class="track-grid">
      <div class="lane-labels">
        ${btn('full',icon('expand',15),'overview','title="查看全部" aria-label="查看全部"')}
        ${label(0,'示范')}${label(1,'原片')}
      </div>
      <div class="viewport" tabindex="0" aria-label="拖动浏览，双指缩放，方向键微调播放位置">
        <div class="ticks"></div>
        <div class="lanes">
          ${state.ids.map(track).join('')}
          <div class="selection">${grip('start','起点')}${grip('end','终点')}</div>
        </div>
        <div class="needle"></div>
      </div>
      <div class="readout" hidden></div>
    </div>
    <div class="trim-row">
      ${btn('startHere',icon('startMark',17)+'<span>设起点<small></small></span>')}
      ${btn('previewRange','','range-loop','title="循环预览选区" aria-label="循环预览选区"')}
      ${btn('endHere','<span>设终点<small></small></span>'+icon('endMark',17))}
    </div>
    <div class="move-row">
      ${btn('earlier',icon('leftStep',15)+'0.05 s','','aria-label="提前 0.05 秒"')}
      ${btn('zero','','reset-offset','title="偏移归零" aria-label="偏移归零"')}
      ${btn('later','0.05 s'+icon('rightStep',15),'','aria-label="延后 0.05 秒"')}
    </div>
  </section>`
}

function editorTransport() {
  return `<div class="transport num">
    <div><b id="now"></b><small> / 00:20</small></div>
    ${ib('play','play','播放或暂停')}
    <div class="history">${ib('undo','undo','撤销')}${ib('redo','redo','重做')}</div>
  </div>`
}

function drawTicks() {
  const ticks = $('.ticks')
  const {span, time} = editor
  const step = [.1,.2,.5,1,2,5,10].find(s => s * ticks.clientWidth / span >= 39) || 10
  const first = Math.floor((time - span / 2) / step) - 1
  const count = Math.ceil(span / step) + 3
  const key = [first, step, count, state.offset].join('/')
  if (ticks.dataset.key !== key) {
    ticks.dataset.key = key
    ticks.innerHTML = Array.from({length: count}, (_,i) => {
      const t = +((first + i) * step).toFixed(2)
      const shown = t >= Math.min(0,state.offset) && t <= Math.max(20,20+state.offset)
      return `<span>${shown ? t + 's' : ''}</span>`
    }).join('')
  }
  ticks.style.setProperty('--step', 100 * step / span + '%')
  ticks.style.transform = `translateX(${50 + 100 * (first * step - time) / span}%)`
}

// Each sample strip is a sequence of twelve 72 × 128 portrait thumbnails.
// Crop individual frames to the lane instead of stretching the strip as users zoom.
function drawFrames(clip, width) {
  const pictures = clip.firstElementChild
  const count = 12 * Math.ceil(width / (12 * 42))
  if (pictures.childElementCount === count) return
  pictures.innerHTML = Array.from({length:count},(_,i)=>{
    const frame = Math.floor(i * 12 / count)
    return `<i style="background-position:${frame*100/11}% 66%"></i>`
  }).join('')
}

function syncTracks() {
  const root = $('.timeline')
  if (!root) return
  const {mode, time, span, lane, waves, loop} = editor
  const move = mode === 'move'
  const [a,b] = state.ranges[0]
  const percent = t => (50 + 100 * (t - time) / span) + '%'
  const width = $('.viewport').clientWidth
  const layoutKey = [width,mode,span,lane,waves,loop,a,b,state.offset,editor.undo.length,editor.redo.length].join('|')
  const control = name => document.querySelector('#screen [data-a="'+name+'"]')
  control('startHere').disabled = time > b-minRange || time < commonLimits(state.offset)[0]
  control('endHere').disabled = time < a+minRange || time > commonLimits(state.offset)[1]
  drawTicks()
  const range = $('.selection')
  range.style.left = percent(a)
  all('.clip').forEach((clip,i)=>clip.style.left = percent(i ? state.offset : 0))
  if (root.dataset.layout === layoutKey) return
  root.dataset.layout = layoutKey
  control('startHere').querySelector('small').textContent=stamp(a)
  control('endHere').querySelector('small').textContent=stamp(b)
  control('previewRange').innerHTML = icon('loop',16) + selectionLength().toFixed(2)+' s'
  control('zero').innerHTML = (lane?'原片 ':'示范 ') + signedTime(lane ? state.offset : -state.offset) + icon('reset',14)
  const pressed = (name,on) => control(name).setAttribute('aria-pressed',String(on))
  root.classList.toggle('moving',move)
  root.classList.toggle('waves',waves)
  pressed('modeTrim',!move)
  pressed('modeMove',move)
  pressed('audio',waves)
  pressed('previewRange',loop)
  control('zoomOut').disabled = span >= 48
  control('zoomIn').disabled = span <= 1
  control('fit').textContent = +(24/span).toFixed(1)+'×'
  control('undo').disabled = !editor.undo.length
  control('redo').disabled = !editor.redo.length
  all('.lane').forEach((row, i) => {
    const label = control('lane-'+i)
    const active = move && i === lane
    pressed('lane-'+i,active)
    const glyph = active ? 'move' : move ? 'pin' : 'film'
    if (glyph !== label.dataset.glyph) {
      label.dataset.glyph = glyph
      label.querySelector('svg').outerHTML = icon(glyph,15)
    }
    row.classList.toggle('chosen',active)
    const clip = row.firstElementChild
    drawFrames(clip,width * sampleLength / span)
    clip.style.width = 100 * sampleLength / span + '%'
  })
  range.style.width = 100 * (b-a) / span + '%'
  range.classList.toggle('narrow',(b-a) / span * $('.viewport').clientWidth < 48)
  const original = $('.lane[data-lane="1"] .clip')
  if (!original.querySelector('.aligned')) {
    for (const piece of state.edits) {
      const marker = document.createElement('i')
      marker.className = 'aligned'
      marker.style.left = piece.start*5+'%'
      marker.style.width = (piece.end-piece.start)*5+'%'
      original.append(marker)
    }
  }
  const limits = commonLimits(state.offset)
  all('.grip').forEach((el,i) => {
    el.tabIndex = move ? -1 : 0
    el.setAttribute('aria-valuemin', i ? a+minRange : limits[0])
    el.setAttribute('aria-valuemax', i ? limits[1] : b-minRange)
    el.setAttribute('aria-valuenow', i ? b : a)
  })
}

function snapshot() {
  return {range: [...state.ranges[0]], offset:state.offset, time:editor.time}
}
function commitChange(previous) {
  if (previous.offset === state.offset && previous.range.every((t,i) => t === state.ranges[0][i])) return
  editor.undo.push(previous)
  if (editor.undo.length > 60) editor.undo.shift()
  editor.redo.length = 0
  syncTracks()
}
function restoreChange(stack, other) {
  if (!stack.length) return
  const last = stack.pop()
  other.push(snapshot())
  setSelection(...last.range,last.offset)
  seekEditor(last.time)
}
function seekEditor(time) {
  editor.time = clamp(time, Math.min(0,state.offset), Math.max(sampleLength,sampleLength+state.offset))
  sync(true)
}
function zoomEditor(span) {
  editor.span = clamp(span,1,48)
  syncTracks()
}
function slideLane(base, delta, snap = true) {
  const sign = editor.lane ? 1 : -1
  let next = clamp(stepTime(base.offset + sign * delta), -19.5, 19.5)
  if (snap && Math.abs(next) < .08) next = 0
  const drift = editor.lane ? 0 : next - base.offset
  const [low,high] = commonLimits(next)
  // Preserve a custom selection as the clip moves, sliding it only at the overlap limits.
  const oldLimits = commonLimits(base.offset)
  const full = base.range.every((t,i) => Math.abs(t-oldLimits[i]) < .001)
  const len = Math.min(high-low,base.range[1]-base.range[0])
  const start = clamp(base.range[0]+drift,low,high-len)
  setSelection(full ? low : start, full ? high : start+len, next)
  seekEditor(base.time+drift)
}
function editAction(key, n) {
  const base = snapshot()
  const [a,b] = base.range
  if (key === 'previewRange') {
    editor.loop = !editor.loop
    if (editor.loop) {
      pause()
      seekEditor(a)
      play()
    } else pause()
    syncTracks()
    return
  }
  pause()
  editor.loop = false
  switch (key) {
    case 'modeTrim': editor.mode = 'trim'; break
    case 'modeMove': editor.mode = 'move'; break
    case 'lane': editor.mode = 'move'; editor.lane = n; break
    case 'audio': editor.waves = !editor.waves; break
    case 'earlier': slideLane(base,-.05,false); break
    case 'later': slideLane(base,.05,false); break
    case 'zero': slideLane(base,editor.lane ? -base.offset : base.offset,false); break
    case 'undo': return restoreChange(editor.undo,editor.redo)
    case 'redo': return restoreChange(editor.redo,editor.undo)
    case 'startHere': setSelection(Math.min(base.time,b-minRange),b); break
    case 'endHere': setSelection(a,Math.max(base.time,a+minRange)); break
    case 'zoomOut': zoomEditor(editor.span*2); break
    case 'zoomIn': zoomEditor(editor.span/2); break
    case 'fit': zoomEditor((b-a)*1.35); seekEditor((a+b)/2); break
    case 'full': zoomEditor((sampleLength+Math.abs(base.offset))*1.2); seekEditor((sampleLength+base.offset)/2); break
  }
  commitChange(base)
  syncTracks()
}

function mountTimeline() {
  const view = $('.viewport')
  const points = new Map()
  const resize = new ResizeObserver(syncTracks)
  resize.observe(view)
  let autoScroll
  editor.unmount = () => {
    cancelAnimationFrame(autoScroll)
    resize.disconnect()
    delete editor.inspect
    editor.loop = false
  }
  const readout = $('.readout')
  let gesture
  const distance = () => Math.max(1,Math.abs([...points.values()][0]-[...points.values()][1]))
  function handleEdge(side, value, base) {
    const [a,b] = base.range
    const start = side === 'start'
    setSelection(start ? Math.min(value,b-minRange) : a, start ? b : Math.max(value,a+minRange))
    const edge = state.ranges[0][start ? 0 : 1]
    editor.inspect = edge
    readout.textContent = (start?'起点 ':'终点 ') + stamp(edge)
    readout.hidden = false
    sync(true)
  }
  // If a handle reaches the screen edge, keep the boundary under the finger
  // while scrolling the underlying clips. One drag can cover the whole movie.
  function followHandle(now) {
    const {rect,span,base,type,pointer,lastFrame} = gesture
    const x = clamp(pointer - rect.left,0,rect.width)
    const pressure = clamp((x-rect.width+18)/18,0,1) - clamp((18-x)/18,0,1)
    const elapsed = Math.min(now-lastFrame,50)/1000
    gesture.lastFrame = now
    const drift = pressure * span * .65 * elapsed
    const start = type === 'start'
    const target = base.range[start ? 0 : 1] + (x + rect.left - gesture.x)*span/rect.width
    const [low,high] = commonLimits(base.offset)
    const canScroll = drift < 0 ? state.ranges[0][start ? 0 : 1] > (start ? low : base.range[0]+minRange) :
      state.ranges[0][start ? 0 : 1] < (start ? base.range[1]-minRange : high)
    if (drift && canScroll) editor.time = clamp(editor.time+drift,low,high)
    handleEdge(type,target + editor.time-base.time,base)
    if (pressure && canScroll) autoScroll = requestAnimationFrame(followHandle)
  }
  view.onpointerdown = e => {
    if (e.button !== 0 || points.size >= 2) return
    pause()
    editor.loop = false
    view.setPointerCapture(e.pointerId)
    points.set(e.pointerId,e.clientX)
    if (points.size === 2) {
      if (gesture.type === 'pinch') return
      cancelAnimationFrame(autoScroll)
      delete view.dataset.drag
      commitChange(gesture.base)
      gesture = {type:'pinch',span:editor.span, distance:distance()}
      delete editor.inspect
      readout.hidden = true
      sync(true)
      return
    }
    const rect = view.getBoundingClientRect()
    const grip = e.target.closest('[data-grip]')
    const lane = e.target.closest('.lane')
    const type = grip ? grip.dataset.grip : editor.mode === 'move' && lane ? 'slide' : 'pan'
    if (type === 'slide') editor.lane = +lane.dataset.lane
    gesture = {type, base:snapshot(), rect, x:e.clientX, span:editor.span}
    view.dataset.drag = type
    syncTracks()
  }
  view.onpointermove = e => {
    if (!points.has(e.pointerId)) return
    points.set(e.pointerId,e.clientX)
    const {type, base, x, rect, span} = gesture
    if (type === 'pinch') {
      if (points.size === 2) zoomEditor(span * gesture.distance / distance())
      return
    }
    if (Math.abs(e.clientX-x)<3 && !gesture.moved) return
    gesture.moved = true
    const delta = (e.clientX-x) * span / rect.width
    if (type === 'pan') seekEditor(base.time-delta)
    else if (type === 'slide') {
      slideLane(base,delta)
      readout.hidden = false
      readout.textContent = (editor.lane?'原片 ':'示范 ') + signedTime(editor.lane?state.offset:-state.offset)
    } else {
      cancelAnimationFrame(autoScroll)
      gesture.pointer = e.clientX
      const now = performance.now()
      gesture.lastFrame ??= now
      followHandle(now)
    }
  }
  function release(e) {
    if (!points.delete(e.pointerId) || points.size) return
    cancelAnimationFrame(autoScroll)
    const {type,base,x,rect,span,moved} = gesture
    if (type === 'pan' && !moved && e.type === 'pointerup') {
      seekEditor(base.time + ((x-rect.left)/rect.width-.5)*span)
    }
    if (base) commitChange(base)
    if (editor.inspect != null) {
      delete editor.inspect
      sync(true)
    }
    readout.hidden = true
    delete view.dataset.drag
    gesture = null
  }
  for (const name of ['pointerup','pointercancel','lostpointercapture']) view.addEventListener(name,release)
  view.onwheel = e => {
    e.preventDefault()
    if (e.ctrlKey || e.metaKey) zoomEditor(editor.span * Math.exp(e.deltaY * .015))
    else {
      pause()
      editor.loop = false
      seekEditor(editor.time + (e.deltaX || e.deltaY) * editor.span / view.clientWidth)
    }
  }
  view.onkeydown = e => {
    if (!['ArrowLeft','ArrowRight','+','=','-'].includes(e.key)) return
    e.preventDefault()
    if (!e.key.startsWith('Arrow')) return editAction(e.key === '-' ? 'zoomOut':'zoomIn')
    const delta = e.key === 'ArrowLeft'?-.05:.05
    pause()
    editor.loop = false
    const base = snapshot()
    if (e.target.dataset.grip) {
      const index = e.target.dataset.grip === 'start' ? 0 : 1
      handleEdge(e.target.dataset.grip, base.range[index]+delta,base)
      readout.hidden = true
      delete editor.inspect
      commitChange(base)
      seekEditor(state.ranges[0][index])
    } else if (editor.mode === 'move') editAction(delta < 0 ? 'earlier' : 'later')
    else seekEditor(editor.time + delta)
  }
  syncTracks()
}
