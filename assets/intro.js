// The camera is also the first usable control. Don't cover it with a loading page.
function launchCamera(){
 const root=document.documentElement
 const lens=$('cameraArt').querySelector('img')
 const animations=[]
 let ended=false,clickTimer
 function finish(){
  if(ended)return
  ended=true
  root.classList.remove('starting')
  clearTimeout(clickTimer)
  animations.forEach(a=>a.cancel())
  for(const event of ['pointerdown','keydown','visibilitychange'])document.removeEventListener(event,finish,true)
 }
 function shutter(){
  if(!ended&&!document.hidden&&localStorage.shutter!=='off'&&window.Phone?.shutter)Phone.shutter()
 }
 if(document.hidden){finish();return}
 if(reduce()||!camera.animate){
  shutter();finish();return
 }
 for(const event of ['pointerdown','keydown','visibilitychange'])document.addEventListener(event,finish,true)
 function animate(el,frames,duration,delay=0){
  const animation=el.animate(frames,{duration,delay,fill:'both',easing:'linear'})
  animations.push(animation)
  return animation
 }
 function start(){
  if(ended||!root.classList.contains('starting'))return finish()
  const box=camera.getBoundingClientRect()
  const dy=Math.round(innerHeight/2-box.top-box.height/2)
  const dx=Math.round(innerWidth/2-box.left-box.width/2)
  const pose=(scale,tilt)=>'translate('+dx+'px,'+dy+'px) rotate('+tilt+'deg) scale('+scale+')'
  animate(camera,[
   {opacity:1,transform:pose(144/box.width,0),easing:'cubic-bezier(.15,.74,.29,1)'},
   {offset:.29,opacity:1,transform:pose(.9,0)},
   {offset:.37,opacity:1,transform:pose(.83,1),easing:'ease-out'},
   {offset:.52,opacity:1,transform:pose(.93,0),easing:'cubic-bezier(.23,.83,.27,1)'},
   {opacity:1,transform:'none'}
  ],990)
  animate($('finder'),[
   {opacity:0,transform:'scale(1.2)'},{opacity:1,transform:'scale(.93)',color:'#ff681b'},
   {opacity:1,transform:'scale(1)',color:'#dfc7b8'}
  ],530,65)
  animate($('flash'),[{opacity:0},{opacity:1,offset:.22},{opacity:0}],190,325)
  animate($('wordmark'),[{opacity:0},{opacity:1,offset:.2},{opacity:1,offset:.72},{opacity:0}],500,130)
  clickTimer=setTimeout(shutter,306)
  for(const el of document.querySelectorAll('#landing header,#hero h2,#lead,#actions,#library')){
   const a=animate(el,[{opacity:0,transform:'translateY(10px)'},{opacity:1,transform:'none'}],305,590)
   a.effect.updateTiming({easing:'cubic-bezier(.18,.78,.25,1)'})
  }
  animations[0].onfinish=finish
 }
 lens.decode().then(start).catch(finish)
}

// An offline exercise with its own data. Only an explicit export writes a file.
const examples=[
 ['手提包','橙色'],['单肩包','雾蓝色'],['链条包','松绿色']
]
let guideStep=0,chosen=1
function chooseExample(i){
 if(i!==chosen)$('tryPrice').value=''
 chosen=i
 $('demoFrame').style.transform='translateX('+((i-1)*104.1667)+'%)'
 document.querySelectorAll('#demoShelf button').forEach((b,j)=>b.setAttribute('aria-pressed',i===j))
 $('demoName').textContent=examples[i][0]
 $('demoColor').textContent=examples[i][1]
}
function startGuide(){
 $('tryPrice').value=''
 $('demoPhoto').src='sample.webp'
 chooseExample(1)
 guidePage(0)
 $('guide').showModal()
}
function guidePage(n){
 guideStep=n
 $('guideCount').textContent=(n+1)+' / 3'
 Array.from($('guideSteps').children).forEach((el,i)=>el.classList.toggle('active',i<=n))
 $('guideTitle').textContent=['先选一件商品','填上拿货价','这件商品录好了'][n]
 $('guideHint').textContent=[
  '点一只包试试。用自己的照片时，拖框选中商品，再点「录入选区」。',
  '点黄格填价。实拍录入时，款式和颜色也能改。',
  '点「保存示例表」试试导出。以后在商品库点「填价」就能继续编辑。'
 ][n]
 $('skipGuide').textContent=n===2?'开始使用':'跳过'
 $('guideNext').textContent=['录入这件','查看结果','保存示例表'][n]
 $('guideBack').hidden=n===0
 $('demoShelf').hidden=n!==0
 $('demoSku').hidden=n===0
 $('practice').hidden=n!==1
 $('demoValue').hidden=n!==2
 $('demoValue').textContent=n===2?'¥'+Number($('tryPrice').value).toFixed(2):''
 $('guideNote').textContent='用样图练习，不会存入商品库。'
 $('guideError').textContent=''
 $('guide').scrollTop=0
 if($('guide').open)$('guideTitle').focus({preventScroll:true})
 move($('guidePanel'),[{opacity:.4,transform:'translateX(8px)'},{opacity:1,transform:'none'}],220)
}
document.querySelectorAll('#demoShelf button').forEach((b,i)=>b.onclick=()=>chooseExample(i))
$('demoShelf').onpointermove=e=>{
 if(e.buttons!==1)return
 const b=$('demoShelf').getBoundingClientRect()
 chooseExample(Math.max(0,Math.min(2,Math.floor((e.clientX-b.left)*3/b.width))))
}
$('tryExample').onclick=()=>{$('tryPrice').value='39.90';$('guideError').textContent=''}
$('tryPrice').oninput=()=>{$('guideError').textContent=''}
$('tryPrice').onkeydown=e=>{
 if(e.key==='Enter'&&!e.isComposing){e.preventDefault();$('guideNext').click()}
}
$('guideBack').onclick=()=>guidePage(guideStep-1)
$('guideNext').onclick=async()=>{
 const button=$('guideNext')
 if(guideStep===0){
  button.disabled=true
  try{
   const photo=$('demoPhoto')
   await photo.decode()
   if(!$('guide').open)return
   const sample=document.createElement('canvas')
   sample.width=photo.naturalWidth/3;sample.height=Math.round(photo.naturalHeight*.7)
   sample.getContext('2d').drawImage(photo,chosen*sample.width,photo.naturalHeight*.15,sample.width,sample.height,0,0,sample.width,sample.height)
   $('demoImage').src=sample.toDataURL('image/jpeg',.92)
   guidePage(1)
  }catch{$('guideError').textContent='样图未能加载，请重试或跳过练习。'}
  finally{button.disabled=false}
  return
 }
 const amount=$('tryPrice').value.trim()
 if(guideStep===1){
  if(!validPrice(amount)){
   $('guideError').textContent='请填写非负价格，最多 8 位整数和 2 位小数。'
   $('tryPrice').focus()
   return
  }
  guidePage(2)
  return
 }
 const [style,color]=examples[chosen]
 const example={style,pic:$('demoImage').src,v:['DEMO-0'+(chosen+1),color+style,'箱包',color,'','',amount,'','']}
 await priceBook([example])
}
$('guide').addEventListener('close',()=>{
 $('demoImage').removeAttribute('src')
 $('tryPrice').value=''
})
launchCamera()

;(()=>{
 const dialog=$('trial'),clip=$('bagClip'),sheet=$('bagSheet'),note=$('trialNote')
 const rows=[['绗缝手提包','米杏色'],['手提包','棕色'],['蝴蝶结手提包','红色']].map(([style,color],i)=>{
  const label=document.createElement('label')
  label.innerHTML='<img alt=""><span>'+style+'<small>'+color+'</small></span><input inputmode="decimal" placeholder="填价格">'
  $('bagRows').append(label)
  return {style,v:['VIDEO-0'+(i+1),color+style,'箱包',color,'','','','',''],input:label.lastChild,img:label.firstChild}
 })
 function showSheet(){
  if(!dialog.open||!sheet.hidden)return
  clip.pause()
  $('watchBag').hidden=true
  sheet.hidden=false
  $('trialTitle').textContent='3 款包，填价就能导出'
  dialog.scrollTop=0
 }
 clip.onended=clip.onerror=$('skipClip').onclick=showSheet
 dialog.addEventListener('close',()=>clip.pause())
 $('tryVideo').onclick=()=>{
  sheet.hidden=true
  $('watchBag').hidden=false
  $('trialTitle').textContent='拍一排包，看看怎么出表'
  note.textContent='离线示例，不会存入商品库。'
  rows.forEach((r,i)=>{r.img.src='bag'+(i+1)+'.jpg'})
  dialog.showModal()
  clip.muted=true
  clip.src='bags.mp4'
  clip.play().catch(e=>{if(e.name!=='AbortError')showSheet()})
 }
 $('fillBags').onclick=()=>rows.forEach((r,i)=>{if(!r.input.value.trim())r.input.value=[88,68,98][i]})
 $('saveBags').onclick=async function(){
  for(const r of rows){
   r.v[6]=r.input.value.trim()
   if(r.v[6]&&!validPrice(r.v[6])){note.textContent='价格请填数字，最多两位小数。';r.input.focus();return}
  }
  if(!rows.some(r=>r.v[6])){note.textContent='先填一个价格，或点「帮我试填价格」。';return}
  this.disabled=true
  try{
   await Promise.all(rows.map(async r=>{
    await r.img.decode()
    const canvas=document.createElement('canvas')
    canvas.width=r.img.naturalWidth;canvas.height=r.img.naturalHeight
    canvas.getContext('2d').drawImage(r.img,0,0)
    r.pic=canvas.toDataURL('image/jpeg',.94)
   }))
   await priceBook(rows)
  }catch{idle('导出失败，请重试。')}finally{this.disabled=false}
 }
})()
