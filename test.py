from playwright.sync_api import sync_playwright
import base64,io,zipfile
from xml.etree import ElementTree
from PIL import Image

def check_images(data,positions):
 z=zipfile.ZipFile(io.BytesIO(base64.b64decode(data)))
 drawing=ElementTree.fromstring(z.read('xl/drawings/drawing1.xml'))
 # editAs on a oneCellAnchor makes some readers discard the entire drawing.
 assert all('editAs' not in a.attrib for a in drawing.findall('{*}oneCellAnchor'))
 assert [(int(a.findtext('{*}from/{*}row')),int(a.findtext('{*}from/{*}col'))) for a in drawing]==positions
 for i,a in enumerate(drawing,1):
  image=Image.open(io.BytesIO(z.read('xl/media/image%d.jpeg'%i)))
  width,height=[int(a.findtext('{*}to/{*}'+k))-int(a.findtext('{*}from/{*}'+k)) for k in ('colOff','rowOff')]
  assert min(width,height)>0 and abs(width/height-image.width/image.height)<.001
 return z

with sync_playwright() as p:
 b=p.chromium.launch(channel="chrome",args=['--no-sandbox'])
 page=b.new_page(viewport={'width':390,'height':840},reduced_motion='reduce')
 errors=[]
 page.on('pageerror',lambda e:errors.append(e))
 page.route('https://shelf.invalid/**',lambda r:r.fulfill(path='assets/'+r.request.url.split('/')[-1]))
 page.add_init_script("""window.calls=[];window.Phone={
  pick(){},shutter(){},save(s){window.file=s;idle()},
  ai(url,key,body){window.sent=JSON.parse(body).messages[0].content[1].image_url.url},
  nextFrame(id,index){calls.push(['next',id,index])},stopVideo(id){calls.push(['stop',id])}
 }""")
 page.goto('https://shelf.invalid/index.html')
 page.wait_for_selector('#empty',state='attached',timeout=4000)
 page.evaluate("""()=>{secret='mock';let a=document.createElement('canvas');a.width=600;a.height=300;let c=a.getContext('2d');c.fillStyle='red';c.fillRect(0,0,300,300);c.fillStyle='blue';c.fillRect(300,0,300,300);receive(a.toDataURL(),true)}""")
 page.wait_for_function("window.sent")
 page.evaluate("""()=>answer(JSON.stringify([{name:'红',style:'翻盖链条包',box:[0,0,500,1000]},{name:'蓝',box:[500,0,1000,1000]}]))""")
 page.locator('#px').click()
 page.locator('article').first.click()
 page.get_by_text('确认入库').click()
 page.wait_for_selector('#edit',state='hidden')
 page.evaluate('exportBook()')
 data=page.evaluate('file')
 z=check_images(data,[(1,0),(2,0)])
 for i in [1,2]:
  im=Image.open(io.BytesIO(z.read('xl/media/image%d.jpeg'%i)))
  assert im.size==(300,300) and im.getpixel((50,50))[(i-1)*2]>240
 page.evaluate('async()=>{await storeAll(items,true);items=[];await importBook(file);await importBook(file)}')
 page.reload()
 page.locator('#library').click()
 page.wait_for_selector('article',timeout=4000)
 print(page.evaluate('items.map(r=>[r.v[1],r.ok,r.pic.length])'))
 assert page.evaluate("items.length===2&&items.every(r=>r.pic.length>100)&&items[0].ok&&items[0].v[1]==='红'&&items[0].style==='翻盖链条包'")

 # 手动框选时先填颜色，不能把占位文字当作商品名或款式。
 page.evaluate("""async()=>{localStorage.aiMode="manual";const photo=items[0].pic;await storeAll(items,true);items=[];receive(photo,true)}""")
 page.wait_for_selector('#manual[open]')
 assert page.locator('#nextFrameBtn').is_hidden()
 assert page.locator('#addCropBtn').inner_text()=='录入整图'
 page.locator('#canvas').click()
 page.locator('#addCropBtn').click()
 assert page.evaluate("items.length===0&&$('hint').textContent.includes('太小')")
 page.locator('#clearBox').click()
 assert page.evaluate("selection===null&&$('addCropBtn').textContent==='录入整图'")
 box=page.locator('#canvas').bounding_box()
 page.mouse.move(box['x']+5,box['y']+5)
 page.mouse.down()
 page.mouse.move(box['x']+box['width']/2,box['y']+box['height']-5,steps=5)
 page.mouse.up()
 assert page.evaluate('selection[2] < selection[3]')
 page.locator('#manual').get_by_text('录入选区',exact=True).click()
 page.locator('#hint').filter(has_text='已录入 1 件').wait_for()
 assert page.locator('#addCropBtn').inner_text()=='录入整图'
 page.evaluate("async()=>{lastRecorded=performance.now()-180;await addCrop()}")
 assert page.evaluate('items.length===1')
 page.locator('#finishBtn').click()
 line=page.locator('#priceRows>div')
 line.get_by_label('颜色').fill('红')
 assert page.evaluate("!items[0].v[1]&&!styleName(items[0])")
 line.get_by_label('款式').fill('红格手提包')
 line.locator('input').fill('12.50')
 page.locator('#pricing').get_by_text('导出 Excel',exact=True).click()
 page.wait_for_function('window.file')
 check_images(page.evaluate('file'),[(1,0)])
 page.evaluate('async()=>{await storeAll(items,true);items=[];await importBook(file)}')
 assert page.evaluate("items.length===1&&items[0].pic&&styleName(items[0])==='红格手提包'&&items[0].v[3]==='红'&&items[0].v[6]==='12.5'")

 # 逐帧读取，取消时只丢弃未录入的画面。已录入的商品仍能在本地读回。
 page.locator('#px').click()
 page.evaluate("window.photo=items[0].pic;pick(3);receiveVideo(7,0,2,photo)")
 page.locator('#manual[open]').wait_for()
 page.locator('#addCropBtn').click()
 page.locator('#nextFrameBtn').click()
 assert page.evaluate("!img&&cv.width===1&&cv.height===1&&$('busy').open")
 assert page.evaluate("calls")==[['next',7,1]]
 page.evaluate("receiveVideo(7,1,2,photo)")
 page.locator('#manual[open]').wait_for()
 assert page.locator('#nextFrameBtn').is_hidden()
 page.evaluate('goBack()')
 page.wait_for_function("videoId===0")
 assert page.evaluate("calls")==[['next',7,1],['stop',7]]
 assert page.evaluate("items.length===2&&!img&&!$('catalog').hidden")

 # 原生 JPEG 符合尺寸时不再压缩。识别失败可手动继续，关闭时停止取帧。
 page.evaluate("secret='mock';pick(3);receiveVideo(8,0,12,photo)")
 page.wait_for_function("window.sent===photo")
 page.evaluate("problem('offline')")
 page.locator('#manual[open]').wait_for()
 page.locator('#manual .top button').click()
 page.wait_for_function("videoId===0")
 assert page.evaluate("calls.slice(2)")==[['stop',8]]
 page.evaluate("pick(3);endVideo()")
 assert page.evaluate("!$('busy').open&&$('notice').textContent.includes('未读取')")
 page.reload()
 page.wait_for_function('items.length===2')

 # The workbook reader must distinguish a formula result of 0 from a missing cache.
 page.evaluate("""async()=>{
  await loadExcel()
  const w=new ExcelJS.Workbook(),s=w.addWorksheet('商品清单')
  s.addRow(['SKU','商品名称','采购价','款式','备注','状态'])
  s.addRow(['A','背包',{formula:'1-1',result:0},'翻盖包','','已确认'])
  s.addRow(['B','背包',{formula:'2+3',result:5},'','原有备注','待确认'])
  s.addRow(['C','手提包',{formula:'10-1'},'','','待确认'])
  await importBook(encode(new Uint8Array(await w.xlsx.writeBuffer())))
 }""")
 assert page.evaluate("items.slice(0,3).map(x=>x.v[6])")==['0','5','']
 assert page.evaluate("$('notice').textContent.includes('1 行公式')&&items[1].v[8]==='原有备注'")
 page.evaluate("""async()=>{
  editItem(items[0]);document.querySelectorAll('#fields input')[1].value='新款背包'
  await commit(true)
 }""")
 assert page.evaluate("styleName(items[0])==='翻盖包'")

 # A delayed price write must not recreate a deleted row.
 page.once('dialog',lambda dialog:dialog.accept())
 page.evaluate("""async()=>{
  prices()
  const field=document.querySelector('#priceRows input')
  for(const price of ['2','21','21.','21.1','21.15']){
    field.value=price;field.dispatchEvent(new Event('input'))
  }
  $('pricing').close();editItem(items[0]);await dropItem();await savingPrice
 }""")
 page.reload()
 page.wait_for_function("db&&$('summary').textContent.length>0")
 assert page.evaluate("items.length===4&&!items.some(r=>r.v[0]==='A')&&items[0].v[8]==='原有备注'")
 assert not errors,errors
 print('PASS: Excel data and images, price edits, deletion, manual capture and video')
 b.close()

