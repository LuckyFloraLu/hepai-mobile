// Run with node offline.mjs to package a portable demo with embedded sample media.
import {readFileSync,writeFileSync,readdirSync,mkdirSync} from 'node:fs'
import {fileURLToPath} from 'node:url'
process.chdir(fileURLToPath(new URL('.',import.meta.url)))
const read=f=>readFileSync(f,'utf8')
const types={mp4:'video/mp4',m4a:'audio/mp4',jpg:'image/jpeg',svg:'image/svg+xml'}
const entries=readdirSync('assets').filter(x=>!x.includes('-poster')&&x!=='result-strip.jpg'&&types[x.split('.').pop()])
const assets=entries.map(file=>[file,types[file.split('.').pop()],readFileSync('assets/'+file).toString('base64')])
const init=`const media = Object.fromEntries(${JSON.stringify(assets)}.map(([f,type,data])=>[f,URL.createObjectURL(new Blob([Uint8Array.from(atob(data),c=>c.charCodeAt(0))],{type}))]));document.documentElement.style.setProperty('--photo','url('+media["dance.jpg"]+')');`
const code=(read('timeline.js')+'\n'+read('app.js'))
 .replace(/assets\/\$\{([^}]+)\}([-a-z0-9.]+)/g,(_,expr,ext)=>"${media["+expr+"+'"+ext+"']}")
 .replaceAll('src="assets/result-20s.mp4"',`src="'+media['result-20s.mp4']+'"`)
 .replaceAll("'assets/'+file+'-audio.m4a'","media[file+'-audio.m4a']")
 .replaceAll("'assets/'+asset(state.ids[settings.source])+'-audio.m4a'","media[asset(state.ids[settings.source])+'-audio.m4a']")
 .replaceAll("assets/'+state.ids[1]+'.jpg","'+media[state.ids[1]+'.jpg']+'")
if(code.includes('assets/'))throw Error('Unresolved media reference')
const css=read('style.css').replaceAll('url(assets/dance.jpg)','var(--photo)')
mkdirSync('../artifacts',{recursive:true})
const demo = process.argv.includes('--timeline')
const destination = demo ? 'Hepai-Timeline.html' : 'Hepai.html'
writeFileSync('../artifacts/'+destination,read('index.html')
 .replace('<script src="timeline.js"></script>',demo ? '<script>window.timelineDemo=true</script>' : '')
 .replace('<link rel="stylesheet" href="style.css">',()=>'<style>'+css+'</style>')
 .replace('<script src="app.js"></script>',()=>'<script>'+init+'\n'+code+'</script>'))
