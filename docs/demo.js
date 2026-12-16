const root=document.querySelector('#cameraArt'),shell=document.querySelector('.shell')
root.onpointermove=e=>{
 if(matchMedia('(prefers-reduced-motion: reduce)').matches)return
 const b=root.getBoundingClientRect()
 shell.style.transform='rotate('+(-7+16*((e.clientX-b.left)/b.width-.5))+'deg) translateY('+((e.clientY-b.top)/b.height-.5)*12+'px)'
}
root.onpointerleave=()=>shell.style.transform=''
const samples=[['手提包','米杏色','#f2d9b2','#b78655'],['单肩包','雾蓝色','#91b4d4','#355372'],['链条包','松绿色','#5d9981','#163c33']]
function illustration(i){
 const c=document.createElement('canvas')
 c.width=c.height=320
 const ctx=c.getContext('2d')
 function path(d,fill,stroke,w=2){
  let p=new Path2D(d)
  if(fill){ctx.fillStyle=fill;ctx.fill(p)}
  if(stroke){ctx.lineWidth=w;ctx.strokeStyle=stroke;ctx.stroke(p)}
 }
 const [, ,light,dark]=samples[i]
 const hue=ctx.createLinearGradient(56,100,245,261)
 hue.addColorStop(0,light);hue.addColorStop(1,dark)
 const gold=ctx.createLinearGradient(146,187,173,203)
 gold.addColorStop(0,'#b77c35');gold.addColorStop(.5,'#fff1bf');gold.addColorStop(1,'#9e6926')
 ctx.fillStyle='#0000000d';ctx.beginPath();ctx.ellipse(160,271,114,10,0,0,Math.PI*2);ctx.fill()
 ctx.lineCap='round'
 if(i===0){
  path('M109 133V89C109 21 211 21 211 89V133',null,dark,16)
  path('M109 133V89C109 21 211 21 211 89V133',null,light,9)
  path('M57 137Q59 105 87 105H232Q262 105 264 137L277 246Q279 267 254 267H66Q42 267 44 246Z',hue,dark,3)
  for(let x of [109,211]){ctx.fillStyle=dark;ctx.fillRect(x-9,106,18,47);ctx.fillStyle=gold;ctx.fillRect(x-12,120,24,12)}
  path('M149 179H171V202H149Z',gold)
 }else if(i===1){
  path('M56 154C79 7 227 6 264 155',null,dark,18)
  path('M55 124Q151 179 265 124L285 223Q273 274 149 267Q43 266 35 223Z',hue,dark,3)
  path('M53 145Q151 192 267 145',null,'#ffffff88',3)
  path('M201 164L235 154L249 211L214 219Z',dark)
  path('M208 178L238 170',null,gold,6)
 }else{
  for(let x of [0,16]){ctx.setLineDash([3,9]);path('M'+(61+x)+' 157 Q155 -59 '+(241+x)+' 157',null,'#c1944e',9);ctx.setLineDash([])}
  path('M66 137H254Q278 137 278 161V239Q278 263 254 263H66Q42 263 42 239V161Q42 137 66 137Z',hue,dark,3)
  path('M44 157L160 210L276 157',null,dark,4)
  path('M130 200H190V215H130Z',gold)
 }
 return c.toDataURL()
}
const rows=samples.map(([style,color],i)=>{
 const row=document.createElement('div')
 row.className='row'
 row.innerHTML='<img alt=""><input inputmode="decimal" type="number" min="0" max="99999999" step="0.01" placeholder="填价格"><span></span><span></span>'
 const [img,input,label,tone]=row.children
 img.src=illustration(i)
 input.setAttribute('aria-label',color+style+'拿货价')
 label.textContent=style;tone.textContent=color
 document.querySelector('#rows').append(row)
 return {img,input,style,color}
})
document.querySelector('form').onsubmit=async e=>{
 e.preventDefault()
 const button=e.target.querySelector('button'),msg=document.querySelector('#msg')
 button.disabled=true
 try{
  if(!window.ExcelJS)await new Promise((ok,no)=>{
   const script=document.createElement('script')
   script.src='excel.js';script.onload=ok;script.onerror=no;document.head.append(script)
  })
  const wb=new ExcelJS.Workbook(),s=wb.addWorksheet('商品价格表',{views:[{showGridLines:false}]})
  ;[19,22,18,18].forEach((v,i)=>s.getColumn(i+1).width=v)
  const head=s.addRow(['商品图片','拿货价（元）','款式','颜色'])
  head.height=32
  head.eachCell(c=>{c.fill={type:'pattern',pattern:'solid',fgColor:{argb:'FF1A1C1F'}};c.font={bold:true,color:{argb:'FFFFFFFF'}};c.alignment={vertical:'middle',horizontal:'center'}})
  for(const {img,input,style,color} of rows){
   const r=s.addRow(['',input.value===''?null:input.valueAsNumber,style,color])
   r.height=90
   r.alignment={vertical:'middle',horizontal:'center'}
   const price=r.getCell(2)
   price.numFmt='"¥"#,##0.00';price.fill={type:'pattern',pattern:'solid',fgColor:{argb:'FFFFF0CD'}}
   s.addImage(wb.addImage({base64:img.src,extension:'png'}),{tl:{col:.08,row:r.number-1+.03},ext:{width:110,height:110},editAs:'oneCell'})
  }
  const url=URL.createObjectURL(new Blob([await wb.xlsx.writeBuffer()],{type:'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'}))
  const a=document.createElement('a');a.href=url;a.download='扫货册-示例价格表.xlsx';a.click()
  setTimeout(()=>URL.revokeObjectURL(url),30000)
  msg.textContent='已生成 3 款示例商品的 Excel，价格仍可编辑。'
 }catch{msg.textContent='导出失败，请检查网络后重试。'}finally{button.disabled=false}
}
