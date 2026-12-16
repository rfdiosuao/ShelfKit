from playwright.sync_api import sync_playwright
import base64,io,zipfile
from PIL import Image
with sync_playwright() as p:
 b=p.chromium.launch(channel="chrome",args=['--no-sandbox'])
 page=b.new_page(viewport={'width':390,'height':840})
 page.on('pageerror',lambda e:print(e))
 page.route('https://shelf.invalid/**',lambda r:r.fulfill(path='assets/'+r.request.url.split('/')[-1]))
 page.add_init_script("window.Phone={save(s){window.file=s;idle()},ai(){}}")
 page.goto('https://shelf.invalid/index.html')
 page.wait_for_selector('#empty',state='attached',timeout=4000)
 page.evaluate("""()=>{secret='mock';let a=document.createElement('canvas');a.width=600;a.height=300;let c=a.getContext('2d');c.fillStyle='red';c.fillRect(0,0,300,300);c.fillStyle='blue';c.fillRect(300,0,300,300);receive(a.toDataURL(),true)}""")
 page.wait_for_function("img.complete")
 page.evaluate("""()=>answer(JSON.stringify([{name:'红',box:[0,0,500,1000]},{name:'蓝',box:[500,0,1000,1000]}]))""")
 page.locator('#px').click()
 page.locator('article').first.click()
 page.get_by_text('确认入库').click()
 page.wait_for_selector('#edit',state='hidden')
 page.evaluate('exportBook()')
 data=page.evaluate('file')
 z=zipfile.ZipFile(io.BytesIO(base64.b64decode(data)))
 for i in [1,2]:
  im=Image.open(io.BytesIO(z.read('xl/media/image%d.jpeg'%i)))
  assert im.size==(300,300) and im.getpixel((50,50))[(i-1)*2]>240
 page.evaluate('async()=>{await storeAll(items,true);items=[];await importBook(file);await importBook(file)}')
 page.reload()
 page.locator('#library').click()
 page.wait_for_selector('article',timeout=4000)
 print(page.evaluate('items.map(r=>[r.v[1],r.ok,r.pic.length])'))
 assert page.evaluate("items.length===2&&items.every(r=>r.pic.length>100)&&items.some(r=>r.ok&&r.v[1]==='红')")
 b.close()

