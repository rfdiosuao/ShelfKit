// Compare original crops only. An edited studio render is not a reliable identity.
let skipped=0, supplement=false, selecting=false, matchedRows=[]
const selectionIds=new Set(),features=new WeakMap()
async function fingerprint(r){
 if(features.has(r))return features.get(r)
 const img=new Image();img.src=r.pic
 await img.decode()
 const c=document.createElement('canvas');c.width=c.height=12
 const ctx=c.getContext('2d')
 ctx.imageSmoothingQuality='high';ctx.drawImage(img,0,0,12,12)
 const bytes=ctx.getImageData(0,0,12,12).data
 const result={bytes,ratio:img.width/img.height}
 features.set(r,result);return result
}
const canonical=v=>String(v||'').toLowerCase().replace(/[\s·，。-]/g,'')
async function sameItem(a,b){
 if(!a.pic||!b.pic)return false
 if([4,5].some(i=>a.v[i]&&b.v[i]&&canonical(a.v[i])!==canonical(b.v[i])))return false
 const color=r=>canonical(r.v[3]).replace(/色$/,'')
 if(color(a)&&color(b)&&color(a)!==color(b))return false
 if(a.pic===b.pic)return true
 if(a.v[2]&&b.v[2]&&a.v[2]!==b.v[2])return false
 try{
  const x=await fingerprint(a),y=await fingerprint(b)
  if(Math.abs(Math.log(x.ratio/y.ratio))>.16)return false
  let diff=0,edges=0,changed=0
  for(let i=0;i<x.bytes.length;i+=4){
   let gap=0
   for(let k=i;k<i+3;k++)gap+=Math.abs(x.bytes[k]-y.bytes[k])
   diff+=gap/3
   if(gap>90)changed++
   if(i%48&&Math.abs(x.bytes[i]-x.bytes[i-4])>12)edges++
  }
  const alike=a.style&&canonical(a.style)===canonical(b.style)&&color(a)&&color(a)===color(b)
  return edges>=10&&changed<12&&diff/144<(alike?13:7)
 }catch{return false}
}
async function uniqueCrops(rows){
 const keep=[]
 for(const candidate of rows){
  let duplicate=false
  for(const prior of [...keep,...items]){
   if(await sameItem(candidate,prior)){duplicate=true;break}
  }
  if(!duplicate)keep.push(candidate)
 }
 return keep
}
function selectedGoods(){return items.filter(r=>selectionIds.has(r.id))}
function toggleSelect(on){
 selecting=on;selectionIds.clear()
 $('catalog').classList.toggle('choosing',on)
 $('bulk').hidden=!on
 $('multi').textContent=on?'取消':'多选'
 for(const el of document.querySelectorAll('#catalog .normalAction'))el.hidden=on
 render()
 if(on)move($('bulk'),[{opacity:0,transform:'translate(-50%,20px)'},{opacity:1,transform:'translate(-50%,0)'}])
}
function syncSelection(){
 const rows=selectedGoods(),withPics=rows.some(r=>r.white||r.pic)
 $('chosenCount').textContent='已选 '+rows.length+' 件'
 $('allVisible').textContent=matchedRows.length&&matchedRows.every(r=>selectionIds.has(r.id))?'取消全选':'全选结果'
 $('allVisible').disabled=!matchedRows.length
 $('bulkWhite').disabled=!rows.some(r=>r.pic)
 $('bulkShare').disabled=!withPics
 $('bulkDelete').disabled=$('bulkSite').disabled=!rows.length
}
function markCard(card,r){
 if(!selecting)return
 const checked=selectionIds.has(r.id)
 card.setAttribute('aria-pressed',checked)
 card.querySelector('em').textContent=checked?'✓':''
 card.querySelector('em').className='mark'
}
$('allVisible').onclick=()=>{
 const all=matchedRows.every(r=>selectionIds.has(r.id))
 for(const r of matchedRows)if(all)selectionIds.delete(r.id);else selectionIds.add(r.id)
 render()
}
async function deleteRows(rows){
 if(!rows.length||!confirm('删除这 '+rows.length+' 件商品及图片？删除后无法恢复。'))return
 wait('正在删除…')
 try{
  await savingPrice
  await storeAll(rows,true)
  for(const r of rows){Phone.clearPhoto?.(String(r.id));delete queue[r.id]}
  const removed=new Set(rows.map(r=>r.id))
  items=items.filter(r=>!removed.has(r.id))
  if(selecting)toggleSelect(false)
  if($('edit').open)$('edit').close()
  if($('pricing').open){$('pricing').close();if(items.length)prices()}
  idle('已删除 '+rows.length+' 件商品')
 }catch{idle('删除失败，请重试')}
}
async function asJpeg(src){
 if(src.startsWith('data:image/jpeg;base64,'))return src
 const img=new Image();img.src=src;await img.decode()
 const c=document.createElement('canvas')
 c.width=img.width;c.height=img.height
 const ctx=c.getContext('2d');ctx.fillStyle='#fff';ctx.fillRect(0,0,c.width,c.height);ctx.drawImage(img,0,0)
 return c.toDataURL('image/jpeg',.94)
}
async function shareSelected(){
 const rows=selectedGoods().filter(r=>r.white||r.pic)
 if(!rows.length)return
 if(rows.length>100)return alert('每次最多分享 100 张图片，请分批选择。')
 if(rows.length!==selectionIds.size&&!confirm('部分商品无图，只分享有图的 '+rows.length+' 件？'))return
 try{
  for(const [i,r] of rows.entries()){
   wait('准备图片 '+(i+1)+' / '+rows.length)
   await new Promise(ok=>setTimeout(ok,0))
   if(!Phone.stageImage(await asJpeg(r.white||r.pic),i===0))throw Error()
  }
  Phone.shareImages()
 }catch{idle('无法准备图片，请减少数量后重试。')}
}
// Standard ZIP stored entries. Store UTF-8 CSV and individual JPEGs, not private purchase data.
function siteZip(files){
 const table=Array.from({length:256},(_,n)=>{
  for(let k=0;k<8;k++)n=n&1?0xedb88320^(n>>>1):n>>>1
  return n>>>0
 })
 const u16=n=>[n&255,n>>>8&255],u32=n=>[...u16(n),...u16(n>>>16)]
 const chunks=[],dir=[];let offset=0
 for(const [path,data] of files){
  const name=new TextEncoder().encode(path)
  let crc=-1
  for(const b of data)crc=table[(crc^b)&255]^(crc>>>8)
  const core=[...u16(20),...u16(2048),0,0,0,0,33,0,...u32(~crc),...u32(data.length),...u32(data.length),...u16(name.length),0,0]
  const local=Uint8Array.from([80,75,3,4,...core,...name])
  chunks.push(local,data)
  dir.push(Uint8Array.from([80,75,1,2,20,0,...core,...Array(10).fill(0),...u32(offset),...name]))
  offset+=local.length+data.length
 }
 const size=dir.reduce((n,d)=>n+d.length,0)
 return new Blob([...chunks,...dir,Uint8Array.from([80,75,5,6,0,0,0,0,...u16(files.length),...u16(files.length),...u32(size),...u32(offset),0,0])])
}
async function sitePack(rows){
 if(!rows.length)return alert('请先录入商品')
 $('sheet').close()
 wait('准备建站资料…')
 try{
  await savingPrice
  const files=[],csv=[['SKU','Title','Category','Style','Color','Specification','Material','Price','Image','Original','Status']]
  let bytes=0
  for(const [i,r] of rows.entries()){
   const stem=(i+1)+'-'+r.v[0].replace(/[^a-zA-Z0-9_-]/g,'_').slice(0,60)
   async function add(src,suffix){
    if(!src)return ''
    const path='images/'+stem+suffix+'.jpg'
    const data=Uint8Array.from(atob((await asJpeg(src)).split(',')[1]),c=>c.charCodeAt(0))
    bytes+=data.length
    if(bytes>32000000)throw Error('资料包较大，请用多选分批导出。')
    files.push([path,data]);return path
   }
   const main=await add(r.white||r.pic,'')
   const original=r.white?await add(r.pic,'-original'):main
   csv.push([r.v[0],r.v[1]||styleName(r),r.v[2],styleName(r),r.v[3],r.v[4],r.v[5],'',main,original,'draft'])
  }
  const quote=v=>'"'+String(v||'').replace(/^[\s]*[=+@-]/,m=>"'"+m).replace(/"/g,'""')+'"'
  files.push(['products.csv',new TextEncoder().encode('\ufeff'+csv.map(row=>row.map(quote).join(',')).join('\r\n'))])
  Phone.saveZip(encode(new Uint8Array(await siteZip(files).arrayBuffer())))
 }catch(e){idle(e.message||'建站资料导出失败')}
}

let correcting=false,queue={},checking=false,pollTimer=0
function toggleCorrections(){
 correcting=!correcting
 $('priceRows').classList.toggle('correcting',correcting)
 $('fixPrices').textContent=correcting?'完成':'删除重复项'
}
function supplementFrom(source){
 $('repair').close();$('pricing').close()
 pick(source,true)
}
function inFlight(id){return ['waiting','running','done'].includes(queue[id])}
function jobText(r){
 const state=queue[r.id]
 if(state==='running')return '生成中'
 if(state==='waiting')return '排队中'
 if(state==='done')return '正在保存'
 return state||(r.white?'已完成':'实拍图')
}
function updateJobBar(){
 const busy=items.filter(r=>inFlight(r.id)).length
 const failed=items.filter(r=>queue[r.id]&&!inFlight(r.id)).length
 const missing=items.filter(r=>r.pic&&!r.white&&!inFlight(r.id)).length
 $('jobBar').hidden=!items.length||selecting
 $('batchWhite').disabled=!missing
 $('batchWhite').textContent=missing?'一键生成白底图 · '+missing:busy?'正在生成白底图':'没有待生成商品'
 const status=busy?'队列 · '+busy+' 张':failed?failed+' 张待重试':'白底图队列'
 $('jobOpen').textContent=$('priceQueue').textContent=status
 for(const el of document.querySelectorAll('#list article[data-id],#priceRows>div[data-id]')){
  const state=queue[el.dataset.id]
  const label=state==='running'?'生成中':state==='waiting'?'排队中':state==='done'?'保存中':state?'待重试':''
  if(el.tagName==='ARTICLE'){
   let badge=el.querySelector('i')
   if(!label){badge?.remove();continue}
   if(!badge){badge=document.createElement('i');el.append(badge)}
   badge.textContent=label
  }else{
   let flag=el.querySelector('small')
   if(!flag){flag=document.createElement('small');el.append(flag)}
   flag.textContent=label
  }
 }
 if($('queuePanel').open)drawQueue()
}
function drawQueue(){
 const entries=items.filter(r=>r.pic)
 const failed=entries.filter(r=>queue[r.id]&&!inFlight(r.id))
 $('queueSummary').textContent='已完成 '+entries.filter(r=>r.white&&!queue[r.id]).length+' 张 · '+entries.filter(r=>inFlight(r.id)).length+' 张处理中'
 $('retryJobs').hidden=!failed.length||!official()
 const frag=document.createDocumentFragment()
 for(const r of entries.sort((a,b)=>Number(inFlight(b.id))-Number(inFlight(a.id)))){
  const line=document.createElement('div')
  line.innerHTML='<img loading="lazy" alt=""><span></span><button></button>'
  line.firstChild.src=r.white||r.pic
  line.children[1].textContent=r.v[1]||styleName(r)||r.v[0]
  const btn=line.lastChild
  btn.textContent=jobText(r)
  const retry=queue[r.id]&&!inFlight(r.id)
  if(retry&&official()){btn.textContent+=' · 重试';btn.onclick=()=>enqueuePhotos([r],true)}
  else btn.onclick=()=>editItem(r)
  frag.append(line)
 }
 $('queueRows').replaceChildren(frag)
}
function openQueue(){drawQueue();$('queuePanel').showModal()}
function retryFailed(){enqueuePhotos(items.filter(r=>queue[r.id]&&!inFlight(r.id)),true)}
function fillMissing(){
 const rows=items.filter(r=>r.pic&&!r.white&&!inFlight(r.id))
 if(official())return enqueuePhotos(rows,true)
 if(third())return openStudio()
 alert('请在设置中开启免费自动识别。')
}
const pendingPhotos=new Map(JSON.parse(localStorage.pendingPhotos||'[]'))
function rememberPhotos(rows,styled){
 for(const r of rows)if(r.pic&&!inFlight(r.id))pendingPhotos.set(r.id,styled)
 localStorage.pendingPhotos=JSON.stringify([...pendingPhotos])
}
async function enqueuePhotos(rows,styled){
 if(!official()||!Phone.queuePhoto)return
 rememberPhotos(rows,styled)
 for(const r of rows){
  if(!r.pic||inFlight(r.id)||!items.includes(r))continue
  const look=!styled?'truePhoto':/包|袋|bag|purse/i.test(r.v.slice(1,3).join('')+r.style)?'styledBag':'styledOther'
  queue[r.id]=Phone.queuePhoto(String(r.id),look,r.pic)?'waiting':'加入失败'
  pendingPhotos.delete(r.id)
  localStorage.pendingPhotos=JSON.stringify([...pendingPhotos])
  if(queue[r.id]==='waiting'&&!Phone.runPhotos())$('notice').textContent='系统暂未安排任务，请稍后再试'
  updateJobBar()
  await new Promise(ok=>setTimeout(ok,0))
 }
 pollJobs()
}
let jobsReady=false
function restoreJobs(){
 jobsReady=true
 if(!window.Phone?.photoState)return
 queue=JSON.parse(Phone.photoState())
 if(Object.values(queue).includes('waiting'))Phone.runPhotos()
 const pending=new Map(pendingPhotos)
 pendingPhotos.clear();localStorage.removeItem('pendingPhotos')
 if(official())for(const styled of [true,false])enqueuePhotos(items.filter(r=>pending.get(r.id)===styled&&!queue[r.id]),styled)
 pollJobs()
}
async function pollJobs(){
 if(checking||!window.Phone?.photoState)return
 clearTimeout(pollTimer);checking=true
 try{
  const state=JSON.parse(Phone.photoState())
  const changed=JSON.stringify(queue)!==JSON.stringify(state)
  queue=state
  for(const [id,status] of Object.entries(state)){
   const r=items.find(row=>String(row.id)===id)
   if(!r){Phone.clearPhoto(id);delete queue[id];continue}
   if(status!=='done')continue
   const pic=Phone.photoResult(id)
   if(!pic)continue
   await savingPrice
   if(!items.includes(r))continue
   const old=r.white,previous=r.previousWhite,ok=r.ok
   if(old!==pic){
    r.white=pic;r.previousWhite=old||'';r.ok=false
    try{await storeAll([r])}catch{r.white=old;r.previousWhite=previous;r.ok=ok;throw Error()}
   }
   Phone.clearPhoto(id);delete queue[id]
   if(current===r&&$('edit').open)showPair(r)
   const thumb=document.querySelector('#priceRows>div[data-id="'+id+'"] img')
   if(thumb)thumb.src=pic
   render()
  }
  if(Object.values(queue).includes('waiting'))Phone.runPhotos()
  if(changed)updateJobBar()
 }catch{$('notice').textContent='白底图暂未保存，请检查存储空间。'}
 finally{
  checking=false
  if(!document.hidden&&Object.keys(queue).some(inFlight))pollTimer=setTimeout(pollJobs,1800)
 }
}
document.addEventListener('visibilitychange',()=>{if(!document.hidden&&jobsReady)pollJobs()})
