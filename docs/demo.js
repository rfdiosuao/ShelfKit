const root=document.querySelector('#cameraArt'),shell=document.querySelector('.shell')
root.onpointermove=e=>{
 if(matchMedia('(prefers-reduced-motion: reduce)').matches)return
 const b=root.getBoundingClientRect()
 shell.style.transform='rotate('+(14*((e.clientX-b.left)/b.width-.5))+'deg) translateY('+((e.clientY-b.top)/b.height-.5)*12+'px)'
}
root.onpointerleave=()=>shell.style.transform=''
const samples=[['手提包','橙色'],['单肩包','雾蓝色'],['链条包','松绿色']]
const shelf=new Image()
shelf.src='sample.webp'
const rows=samples.map(([style,color],i)=>{
 const row=document.createElement('div')
 row.className='row'
 row.innerHTML='<img alt=""><input inputmode="decimal" type="number" min="0" max="99999999" step="0.01" placeholder="填价格"><span></span><span></span>'
 const [img,input,label,tone]=row.children
 img.alt=color+style
 input.setAttribute('aria-label',color+style+'拿货价')
 label.textContent=style;tone.textContent=color
 document.querySelector('#rows').append(row)
 return {img,input,style,color,sku:'DEMO-0'+(i+1)}
})
const ready=shelf.decode().then(()=>{
 const crop=document.createElement('canvas')
 crop.width=shelf.naturalWidth/3;crop.height=Math.round(shelf.naturalHeight*.7)
 const ctx=crop.getContext('2d')
 rows.forEach(({img},i)=>{
  ctx.drawImage(shelf,i*crop.width,shelf.naturalHeight*.15,crop.width,crop.height,0,0,crop.width,crop.height)
  img.src=crop.toDataURL('image/jpeg',.92)
 })
 return Promise.all(rows.map(({img})=>img.decode())).then(()=>true)
}).catch(()=>{document.querySelector('#msg').textContent='样图加载失败，请刷新页面。';return false})
document.querySelector('form').onsubmit=async e=>{
 e.preventDefault()
 const button=e.target.querySelector('button'),msg=document.querySelector('#msg')
 button.disabled=true
 try{
  if(!await ready)return
  if(!window.ExcelJS)await new Promise((ok,no)=>{
   const script=document.createElement('script')
   script.src='excel.js';script.onload=ok;script.onerror=no;document.head.append(script)
  })
  const wb=new ExcelJS.Workbook(),s=wb.addWorksheet('商品价格表',{views:[{showGridLines:false}]})
  ;[19,22,18,18,18].forEach((v,i)=>s.getColumn(i+1).width=v)
  const head=s.addRow(['商品图片','拿货价（元）','款式','颜色','SKU'])
  head.height=32
  head.eachCell(c=>{c.fill={type:'pattern',pattern:'solid',fgColor:{argb:'FF1A1C1F'}};c.font={bold:true,color:{argb:'FFFFFFFF'}};c.alignment={vertical:'middle',horizontal:'center'}})
  for(const {img,input,style,color,sku} of rows){
   const r=s.addRow(['',input.value===''?null:input.valueAsNumber,style,color,sku])
   r.height=90
   r.alignment={vertical:'middle',horizontal:'center'}
   const price=r.getCell(2)
   price.numFmt='"¥"#,##0.00';price.fill={type:'pattern',pattern:'solid',fgColor:{argb:'FFFFF0CD'}}
   const height=104,width=height*img.naturalWidth/img.naturalHeight
   const corner=(x,y)=>({nativeCol:0,nativeRow:r.number-1,nativeColOff:Math.round(x*9525),nativeRowOff:Math.round(y*9525)})
   s.addImage(wb.addImage({base64:img.src,extension:'jpeg'}),{
    tl:corner((133-width)/2,8),br:corner((133+width)/2,112),editAs:'oneCell'
   })
  }
  s.autoFilter='A1:E'+(rows.length+1)
  const url=URL.createObjectURL(new Blob([await wb.xlsx.writeBuffer()],{type:'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'}))
  const a=document.createElement('a');a.href=url;a.download='扫货册-示例价格表.xlsx';a.click()
  setTimeout(()=>URL.revokeObjectURL(url),30000)
  msg.textContent='已生成 3 款示例商品的 Excel，价格仍可编辑。'
 }catch{msg.textContent='导出失败，请检查网络后重试。'}finally{button.disabled=false}
}
