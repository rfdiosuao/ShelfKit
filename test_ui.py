"""Offline checks for the first-run path. Run from the repository root."""
from base64 import b64decode, b64encode
from io import BytesIO
from xml.etree import ElementTree as ET
from zipfile import ZipFile

from playwright.sync_api import sync_playwright

URL = "https://shelf.invalid/index.html"


def run(browser):
    page = browser.new_page(viewport={"width": 390, "height": 844}, has_touch=True)
    page.set_default_timeout(8000)
    errors = []
    page.on("pageerror", lambda exc: errors.append(exc))
    page.route("https://shelf.invalid/**",
               lambda route: route.fulfill(path="assets/" + route.request.url.split("/")[-1]))
    page.add_init_script("""window.shots=0; window.Phone={
        shutter(){shots++}, save(data){window.saved=data;idle('已保存 Excel')},
        pick(source){window.picked=source;idle()}
    }""")
    page.goto(URL)
    page.wait_for_function("document.querySelector('#empty') && !document.documentElement.classList.contains('starting')")
    assert page.evaluate("shots===1 && !window.ExcelJS && !$('demoPhoto').hasAttribute('src')")
    page.locator("#mode").tap()
    page.locator("#soundOn").uncheck()
    page.locator("#prefs .dark").tap()
    page.reload()
    page.wait_for_function("document.querySelector('#empty') && !document.documentElement.classList.contains('starting')")
    assert page.evaluate("shots===0 && localStorage.shutter==='off'")
    page.emulate_media(reduced_motion="reduce")
    page.locator("#helpBtn").tap()
    page.locator("#skipGuide").tap()
    page.locator("#helpBtn").tap()
    page.get_by_label("选绿色链条包").tap()
    page.locator("#guideNext").tap()
    page.locator("#tryPrice").fill("3.456")
    page.locator("#guideNext").tap()
    assert page.locator("#guideError").is_visible()
    page.locator("#tryExample").tap()
    page.locator("#guideNext").tap()
    assert page.locator("#demoValue").inner_text() == "¥39.90"
    page.locator("#guideBack").tap()
    page.locator("#tryPrice").fill("12.35")
    page.locator("#tryPrice").press("Enter")
    page.locator("#guideNext").tap()
    page.wait_for_function("window.saved")
    book = ZipFile(BytesIO(b64decode(page.evaluate("saved"))))
    cells = ET.fromstring(book.read("xl/worksheets/sheet1.xml"))
    assert cells.findtext(".//{*}c[@r='B2']/{*}v") == "12.35"
    labels = book.read("xl/sharedStrings.xml").decode()
    assert "链条包" in labels and "松绿色" in labels and "DEMO-03" in labels
    assert len([f for f in book.namelist() if f.startswith("xl/media/image")]) == 1
    assert page.evaluate("!items.length && !$('landing').hidden && $('guide').open")
    page.locator("#skipGuide").tap()
    page.evaluate("saved=null")
    page.locator("#tryVideo").tap()
    page.wait_for_selector("#bagSheet")
    assert page.evaluate("$('bagClip').ended")
    page.locator("#bagRows input").first.fill("59.90")
    page.locator("#fillBags").tap()
    page.locator("#saveBags").tap()
    page.wait_for_function("window.saved")
    book = ZipFile(BytesIO(b64decode(page.evaluate("saved"))))
    assert len([f for f in book.namelist() if f.startswith("xl/media/image")]) == 3
    assert ET.fromstring(book.read("xl/worksheets/sheet1.xml")).findtext(".//{*}c[@r='B2']/{*}v") == "59.9"
    assert page.evaluate("!items.length")
    page.locator("#trial .top button").tap()
    page.locator("#record").tap()
    assert page.evaluate("picked===6")
    page.locator("#cameraArt").tap()
    assert page.evaluate("picked===1")
    for n, label in enumerate(["相册照片", "手机视频", "Excel 表格"], 2):
        page.locator("#actions button").last.tap()
        page.locator("#source button").filter(has_text=label).tap()
        assert page.evaluate("picked") == n
    page.reload()
    page.wait_for_selector("#empty", state="attached")
    assert page.evaluate("!items.length && !window.ExcelJS && shots===0")

    # A large library must remain searchable past the first batch, including by style.
    page.evaluate("""() => {items=Array.from({length:110},(_,i)=>({
        id:i+1, v:['sku-'+i,'样品','','','','','','',''], style:'背包'+i, ok:i%2===0
    })); render()}""")
    page.locator("#library").tap()
    assert 0 < page.locator("article").count() < 110
    page.locator("#moreItems").tap()
    page.locator("#query").fill("背包109")
    page.wait_for_function("document.querySelectorAll('article').length===1")
    assert "sku-109" in page.locator("article").text_content()
    page.locator("#query").fill("")
    page.wait_for_selector("#moreItems")
    while page.locator("#moreItems").is_visible():
        page.locator("#moreItems").tap()
    assert page.locator("article").count() == 110
    assert not errors, errors
    print("PASS: launch, mute, tutorial, sample XLSX, source picker, search and paging")
    page.close()


def website(browser):
    """The public demo should produce a workbook the Android UI can import."""
    page = browser.new_page(viewport={"width": 360, "height": 740}, reduced_motion="reduce")
    errors = []
    page.on("pageerror", lambda exc: errors.append(exc))
    page.route("https://pages.invalid/**",
               lambda route: route.fulfill(path="docs/" + route.request.url.split("/")[-1]))
    page.route("https://shelf.invalid/**",
               lambda route: route.fulfill(path="assets/" + route.request.url.split("/")[-1]))
    page.goto("https://pages.invalid/index.html")
    assert page.evaluate("!window.ExcelJS && document.body.scrollWidth <= innerWidth")
    page.get_by_text("用视频试一遍", exact=True).click()
    page.locator("#rows input").first.fill("39.90")
    page.locator("#rows input").nth(1).fill("0")
    with page.expect_download() as result:
        page.locator("form button").click()
    data = result.value.path().read_bytes()
    page.goto(URL)
    page.wait_for_selector("#empty", state="attached")
    page.evaluate("data => importBook(data)", b64encode(data).decode())
    assert page.evaluate("items.map(r=>[r.v[0],r.style,r.v[3],r.v[6],!!r.pic])") == [
        ["DEMO-01", "绗缝手提包", "米杏色", "39.9", True],
        ["DEMO-02", "手提包", "棕色", "0", True],
        ["DEMO-03", "蝴蝶结手提包", "红色", "", True],
    ]
    # No external calls. The mock rejects the second request to exercise partial failures.
    page.evaluate("""async () => {
      window.whiteCalls=0; window.pending=0; window.peak=0
      window.Phone={white(token,url,key,pic){
        if(url!=='https://model.invalid/v1/images/edits')throw Error('endpoint')
        const fail=++whiteCalls===2
        peak=Math.max(peak,++pending)
        setTimeout(()=>{pending--;whiteDone(token,fail?'':pic,fail?'HTTP 503':'')},25)
      }}
      endpoint='https://model.invalid/v1/chat/completions';secret='offline-test'
      await generateWhite()
    }""")
    assert page.evaluate("whiteCalls===3 && peak===3 && items.every(r=>r.pic)")
    assert page.evaluate("items.map(r=>!!r.white)") == [True, False, True]
    page.evaluate("generateWhite()")
    assert page.evaluate("whiteCalls===4 && items.every(r=>r.pic && r.white)")
    assert not errors, errors
    print("PASS: web demo to Android, offline white-background mock, retry missing only")
    page.close()


def catalog_flow(browser):
    page = browser.new_page(viewport={"width": 360, "height": 760}, has_touch=True)
    page.set_default_timeout(6000)
    errors = []
    page.on("pageerror", lambda exc: errors.append(exc))
    page.route("https://shelf.invalid/**",
               lambda route: route.fulfill(path="assets/" + route.request.url.split("/")[-1]))
    page.add_init_script("""window.Phone={
      shutter(){},pick(){},ai(){window.sent=true},
      queuePhoto(id,style,pic){localStorage.task=id;localStorage.state='waiting';return true},
      runPhotos(){return true},
      photoState(){return JSON.stringify(localStorage.task?{[localStorage.task]:localStorage.state}:{})},
      clearPhoto(){localStorage.removeItem('task')},
      photoResult(){return items[0].pic.replace('jpeg','jpg')},
      stageImage(){return true},shareImages(){window.shared=true;idle()},
      saveZip(data){window.archive=data;idle()}
    }""")
    page.goto(URL)
    page.wait_for_function("jobsReady")
    page.evaluate("""async()=>{
      const image=new Image();image.src='bag1.jpg';await image.decode()
      const c=document.createElement('canvas');c.width=image.width;c.height=image.height
      c.getContext('2d').drawImage(image,0,0)
      pick(1);receive(c.toDataURL('image/jpeg'))
    }""")
    page.wait_for_function("window.sent")
    page.evaluate("""async()=>{
      const row={box:[0,0,1000,1000],color:'白',name:'包'}
      await answer(JSON.stringify([row,row]))
    }""")
    page.wait_for_function("items.length===1 && skipped===1 && localStorage.task")
    page.locator('#priceRows input').first.fill('39.90')
    page.evaluate("savingPrice")
    page.wait_for_function("document.body.scrollWidth<=innerWidth && !$('busy').open")
    page.reload()
    page.wait_for_function("jobsReady && items.length && inFlight(items[0].id)")
    page.evaluate("localStorage.state='生成失败';pollJobs()")
    page.evaluate("retryFailed()")
    page.wait_for_function("localStorage.state==='waiting' && !checking")
    page.evaluate("localStorage.state='done';pollJobs()")
    assert page.evaluate("items[0].v[6]==='39.90' && items[0].white!==items[0].pic && !!items[0].white")
    assert page.evaluate("uniqueCrops(items).then(rows=>!rows.length)")
    page.evaluate("catalog(true);toggleSelect(true);$('allVisible').click();shareSelected()")
    page.wait_for_function("window.shared")
    page.evaluate("sitePack(selectedGoods())")
    with ZipFile(BytesIO(b64decode(page.evaluate("archive")))) as z:
        assert not z.testzip() and len(z.namelist())==3
        csv=z.read('products.csv').decode('utf-8-sig')
        assert '39.90' not in csv and 'draft' in csv
        assert all(n in csv for n in z.namelist() if n.endswith('.jpg'))
    page.on('dialog',lambda d:d.accept())
    page.evaluate("deleteRows(selectedGoods())")
    assert page.evaluate("!items.length") and not errors, errors
    page.close()
    print('PASS: photo queue, dedup, reload, price, retry, sharing, ZIP, deletion')


def queue_controls(browser, preview=False, width=360, height=760):
    page=browser.new_page(viewport={"width":width,"height":height}, has_touch=True, reduced_motion="reduce")
    page.set_default_timeout(6000)
    errors=[]
    page.on("pageerror",lambda exc: errors.append(exc))
    page.route("https://shelf.invalid/**",
               lambda route: route.fulfill(path="assets/" + route.request.url.split("/")[-1]))
    page.add_init_script("""window.state=JSON.parse(localStorage.status||'{}')
      window.calls=0
      window.photo=async n=>{
        const image=new Image();image.src='bag'+n+'.jpg';await image.decode()
        const c=document.createElement('canvas');c.width=image.width;c.height=image.height
        c.getContext('2d').drawImage(image,0,0)
        return c.toDataURL('image/jpeg')
      }
      window.Phone={
        shutter(){},photosPaused(){return localStorage.paused==='yes'},
        setPhotosPaused(v){localStorage.paused=v?'yes':'no';return true},
        photoState(){return JSON.stringify(state)},
        queuePhoto(key,style,pic){
          window.lastJob={key,pic}
          state[key]='waiting';localStorage.status=JSON.stringify(state);return true
        },
        runPhotos(){calls++;return true},
        photoResult(){return window.resultPhoto},
        clearPhoto(key){delete state[key];localStorage.status=JSON.stringify(state)},
        retakePhoto(key){window.shooting=key},
        endRetake(){window.shooting=''}
      }""")
    page.goto(URL)
    page.wait_for_function("jobsReady")
    page.evaluate("""async()=>{
      const pics=await Promise.all([photo(1),photo(2),photo(3)])
      const names=['米白色绗缝手提包','棕色手提包','红色蝴蝶结手提包']
      items=Array.from({length:12},(_,i)=>({
          id:112-i,pic:pics[i%3],ok:true,style:'手提包',
          v:['SKU'+i,names[i%3],'女包','米白色','','','39.90','供货商','备注']
      }))
      await storeAll(items)
      catalog(true)
      await enqueuePhotos(items.slice(0,10),true)
      state[112]=state[111]='running';await pollJobs()
      prices()
    }""")
    page.locator('#priceQueue').tap()
    page.locator('#pauseJobs').tap()
    assert page.evaluate("queuePaused && Phone.photosPaused() && $('queueHint').textContent.includes('2 张')")
    assert page.locator('#queueRows [data-state=paused]').count()==8
    assert page.locator('#pauseJobs').inner_text()=='继续生成'
    assert page.evaluate("$('queuePanel').scrollWidth<=$('queuePanel').clientWidth && $('queueRows').scrollWidth<=$('queueRows').clientWidth")
    if preview:
        page.screenshot(path='out/paused-'+str(width)+'.png')
    page.evaluate("""async()=>{
       window.resultPhoto=await photo(3)
       state[112]='done';state[111]='生成失败'
       await pollJobs()
       localStorage.status=JSON.stringify(state)
    }""")
    page.reload()
    page.wait_for_function("jobsReady && items.length===12")
    assert page.evaluate("queuePaused && calls===0 && items[0].white && items[0].v[6]==='39.90'")
    page.locator('#library').tap()
    page.locator('#jobOpen').tap()
    target='#queueRows [data-id="110"]'
    page.locator(target+' .jobThumb').tap()
    assert page.evaluate("shooting==='110'")
    page.evaluate("receiveRetake('110','','')")
    assert page.evaluate("!retakeDraft && queue[110]==='waiting' && !$('busy').open")
    page.locator(target+' .retake').tap()
    page.evaluate("async()=>receiveRetake(shooting,await photo(1),'')")
    assert page.locator('#generateRetake').inner_text()=='换图并排队'
    if preview:
        page.screenshot(path='out/retake-'+str(width)+'.png')
    page.locator('#retakePanel .top button').tap()
    page.wait_for_function("!retakeDraft")
    assert page.evaluate("async()=>items[2].pic===await photo(3) && queue[110]==='waiting'")
    page.locator(target+' .jobThumb').tap()
    page.evaluate("async()=>receiveRetake(shooting,await photo(2),'')")
    page.locator('#shootAgain').tap()
    page.evaluate("async()=>receiveRetake(shooting,await photo(1),'')")
    page.locator('#generateRetake').tap()
    page.wait_for_function("!retakeDraft && !$('busy').open")
    assert page.evaluate("""async()=>{
      const r=items[2]
      return calls===0&&queuePaused&&items.length===12&&r.id===110&&r.v[0]==='SKU2'&&
        r.v[6]==='39.90'&&r.v[8]==='备注'&&r.style==='手提包'&&!r.ok&&
        r.pic===await photo(1)&&lastJob.pic===r.pic&&lastJob.key===String(r.photoId)&&
        !state['110']&&state[r.photoId]==='waiting'
    }""")
    page.evaluate("state['110']='done';pollJobs()")
    assert page.evaluate("!items[2].white && queue[110]==='waiting'")
    page.locator('#pauseJobs').tap()
    assert page.evaluate("!queuePaused && calls>0")
    page.evaluate("async()=>{window.resultPhoto=await photo(2);state[items[2].photoId]='done';await pollJobs()}")
    assert page.evaluate("items[2].white===resultPhoto && !queue[110] && !Phone.photosPaused()")
    page.locator('#pauseJobs').tap()
    page.locator(target+' .jobThumb').tap()
    page.reload()
    page.wait_for_function("jobsReady")
    page.evaluate("async()=>receiveRetake(jobKey(items[2]),await photo(3),'')")
    page.locator('#useRetake').tap()
    page.wait_for_function("!retakeDraft && !$('busy').open")
    assert page.evaluate("""async()=>items[2].pic===await photo(3)&&!!items[2].previousWhite&&
        !items[2].white&&!queue[110]&&calls===0&&queuePaused""")
    page.reload()
    page.wait_for_function("jobsReady")
    assert page.evaluate("async()=>items.length===12 && items[2].pic===await photo(3) && queuePaused && !queue[110]")
    assert not errors,errors
    print("PASS: pause/resume, reload, active results, retake, cancel, photo-only, stale return, camera recreation")
    page.close()


def free_mode(browser):
    page = browser.new_page(viewport={"width": 360, "height": 760}, has_touch=True)
    page.set_default_timeout(6000)
    errors = []
    page.on("pageerror", lambda exc: errors.append(exc))
    page.route("https://shelf.invalid/**",
               lambda route: route.fulfill(path="assets/" + route.request.url.split("/")[-1]))
    page.add_init_script("""window.Phone={
      shutter(){},
      ai(url,key,body){window.requested=[url,key,JSON.parse(body).model];idle()},
      white(id,url,key,pic){window.imageRoute=[url,key];whiteDone(id,pic,'')}
    }""")
    page.goto(URL)
    page.wait_for_selector("#empty", state="attached")
    assert page.evaluate("official() && !secret && !document.querySelector('#star')")
    assert page.locator("#shoot.dark").is_visible()
    page.evaluate("""async()=>{
      const img=new Image();img.src='bag1.jpg';await img.decode()
      const c=document.createElement('canvas');c.getContext('2d').drawImage(img,0,0)
      window.sample=c.toDataURL('image/jpeg')
      receive(sample)
    }""")
    page.wait_for_function("window.requested")
    assert page.evaluate("requested") == ["","","gpt-6-luna"]
    page.evaluate("""async()=>{items=[{id:1,v:['1','包','','','','','','',''],pic:sample,style:'包'}];await generateWhite()}""")
    assert page.evaluate("imageRoute") == ["",""]
    page.evaluate("""()=>{settings();$('key').value='third';$('key').dispatchEvent(new Event('input'))
      $('url').value='https://third.invalid/v1/chat/completions';$('model').value='other';configure();receive(sample)}""")
    page.wait_for_function("requested[2]==='other'")
    assert page.evaluate("requested") == ["https://third.invalid/v1/chat/completions","third","other"]
    assert page.evaluate("!official()&&secret==='third'")
    assert not errors, errors
    print("PASS: anonymous startup, vision, image routing and third-party isolation")
    page.close()


def updates(browser, preview=None):
    page = browser.new_page(viewport={"width": 390, "height": 844}, has_touch=True)
    page.set_default_timeout(6000)
    errors = []
    page.on("pageerror", lambda exc: errors.append(exc))
    page.route("https://shelf.invalid/**",
               lambda route: route.fulfill(path="assets/" + route.request.url.split("/")[-1]))
    page.add_init_script("""window.Phone={
      shutter(){},version(){return '1.11.0'},preload(){return localStorage.mockAuto!=='off'},
      setPreload(x){localStorage.mockAuto=x?'on':'off'},
      remember(url,k){localStorage.mockURL=k?url:'';return true},
      remembered(url){return !!url&&url===localStorage.mockURL},
      update(a){window.action=a}
    }""")
    page.goto(URL)
    page.wait_for_selector("#empty",state="attached")
    assert page.evaluate("action==='auto'")
    page.evaluate("""window.releaseMock={tag:'v1.12.0',size:986302,notes:'• 录视频时，商品识别更快了。\\n• 修复部分手机导出 Excel 时图片错位的问题。'}
        ;updateState('available',0,releaseMock)""")
    assert not page.locator("#upgrade").is_visible()
    assert page.evaluate("!$('newVersion') && !$('lead') && $('mode').classList.contains('hasUpdate')")
    page.locator("#mode").tap()
    assert page.locator("#prefs #preload").is_checked()
    assert "v1.12.0" in page.inner_text("#updateEntry")
    page.locator("#updateEntry").tap()
    assert len(page.inner_text("#releaseNotes").splitlines())==2
    page.locator("#upgradeAction").tap()
    assert page.evaluate("action==='download'")
    page.evaluate("updateState('loading',42,releaseMock)")
    assert page.locator("#upgradeAction").is_disabled()
    page.evaluate("updateState('ready',100,releaseMock)")
    if preview:
        page.wait_for_timeout(550)
        page.screenshot(path=preview)
    page.locator("#postpone").tap()
    page.wait_for_selector("#upgrade",state="hidden")
    assert page.evaluate("!$('mode').classList.contains('hasUpdate')")
    assert "待安装" in page.inner_text("#updateEntry")
    page.locator("#preload").uncheck()
    page.locator("#prefs .row button").first.tap()
    page.wait_for_selector("#prefs",state="hidden")
    page.locator("#mode").tap()
    assert page.locator("#preload").is_checked()
    page.locator("#preload").uncheck()
    page.locator("#prefs .dark").tap()
    assert page.evaluate("!Phone.preload()")
    page.locator("#mode").tap()
    page.locator("#updateEntry").tap()
    page.locator("#upgradeAction").tap()
    assert page.evaluate("!Phone.preload()&&action==='install'")
    page.evaluate("updateState('blocked',0,releaseMock)")
    assert '允许' in page.inner_text("#upgradeStatus")
    page.evaluate("updateState('error',0,releaseMock)")
    assert '重试' in page.inner_text("#upgradeAction")
    page.evaluate("""()=>{$('upgrade').close();$('url').value='https://example.invalid/v1/chat/completions'
      $('model').value='model';$('key').value='mock-only';$('rememberKey').checked=true;configure()}""")
    assert page.evaluate("third()&&!secret&&!JSON.stringify(localStorage).includes('mock-only')")
    page.reload()
    page.wait_for_selector("#empty",state="attached")
    assert page.evaluate("third()&&!secret && !window.action")
    page.locator("#mode").tap()
    assert not page.locator("#preload").is_checked()
    page.locator("#updateEntry").tap()
    assert page.evaluate("action==='check'")
    page.evaluate("updateState('current',0,null)")
    page.locator("#postpone").tap()
    page.wait_for_selector("#upgrade",state="hidden")
    page.locator("#preload").check()
    page.locator("#prefs .dark").tap()
    assert page.evaluate("Phone.preload() && action==='auto'")
    page.evaluate("settings();$('forgetKey').click()")
    assert page.evaluate("!third()&&!localStorage.mockURL&&!official()")
    assert not errors, errors
    print("PASS: simulated update, progress, postpone, install, error and provider key preferences")
    page.close()


if __name__ == "__main__":
    with sync_playwright() as driver:
        browser = driver.chromium.launch(channel="chrome")
        try:
            run(browser)
            website(browser)
            catalog_flow(browser)
            queue_controls(browser)
            free_mode(browser)
            updates(browser)
        finally:
            browser.close()
