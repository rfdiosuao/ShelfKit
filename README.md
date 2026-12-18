<h1 align="center">
  <img src="docs/cover.webp" width="100%" alt="扫货册 ShelfKit · 拍一排货，做一张带图价格表">
</h1>

<p align="center">
  <img src="docs/badges.svg" width="480" alt="Android 10 及以上 · 离线录入 · Excel XLSX · AI 可选 · MIT 开源">
</p>

<p align="center">
  <strong><a href="https://github.com/rfdiosuao/ShelfKit/releases/latest/download/ShelfKit.apk">下载 APK</a></strong>
  · <a href="https://rfdiosuao.github.io/ShelfKit/#demo">在线试填</a>
  · <a href="https://github.com/rfdiosuao/ShelfKit/releases">发布记录</a>
  · <a href="https://github.com/rfdiosuao/ShelfKit/issues">反馈问题</a>
</p>

在档口拍了几十张照片，回去却记不清哪件货报了什么价？**扫货册把商品图、拿货价、款式和颜色放在同一行。** 现场只来得及拍照也没关系，回来再从相册选图、补价、导出 Excel。

**安卓版 v1.12.0 免费使用，无需登录或订阅。** 默认开启云端识别，拍照即可。想离线手动录入，可以在设置中关闭「免费云端识别」。

## 第一次用，先试一件

点首页右上角的 **新手教程**，选一只包、填个价格，再点 **保存示例表**。得到的是一份可以打开的 `.xlsx` 文件，练习商品不会混进你的商品库。教程随时可以跳过或重来。

<img src="docs/screens.webp" width="100%" alt="先在货架照片上框选绿色链条包，再给三件商品填价，最后回到商品库核对图片和资料">

### 用自己的照片做一张表

**第一次用？** 点「试用示例」，看完短片，填一格价格，导出带三张实拍图的 Excel。示例使用预先整理的数据，离线可用，不写入商品库。

1. **拍一排货。** 点「拍照」，对准货架等画面清晰再拍。也可以录视频。手机里已有素材，就点「导入文件」。
2. **核对商品。** 识别后自动出表。若个别商品没识别到，可手动框选。
3. **填价发给同事。** 点「完成」，在浅黄色格子填拿货价。点款式、颜色可以修改，按回车跳到下一件。点「导出 Excel」选保存位置。

> **拍视频的小窍门**　正对一排商品，慢慢移动 10 到 20 秒，让边缘和提手完整入镜。每段视频最多均匀抽取 12 帧，手动录入时点「下一帧」继续。遇到遮挡、重复画面或「疑似重复」标记，请对照实物核实。

## 要发价格表，还是备份商品库？

| 你想做的事 | 在哪里点 | 文件里有什么 |
| --- | --- | --- |
| 发给采购或同事 | 商品库 → 填价 → 导出 Excel | 图片、拿货价、款式、颜色和 SKU。有白底图时优先使用白底图 |
| 换手机、重装前备份 | 商品库 → Excel → 导出全部 | 原始裁图、已有白底图、商品资料、款式、供应商、备注和确认状态 |
| 接着整理旧表 | 首页 → 导入文件 → Excel 表格 | 读取首个工作表，保留原有商品，不批量覆盖同 SKU 的价格 |

- **价格可以先留空。** 0 元会作为数字保留。导入含公式的表格前，建议先在表格软件中计算并保存，或把价格列粘贴为数值。
- **导入限制。** 选择未加密的 `.xlsx` 文件，大小不超过 24 MB。第一行需要有「商品名称」或「SKU」，图片支持按行锚定的 JPEG 和 PNG。大于 24 MB 的导出表可在电脑打开，无法直接导回应用。
- **重复 SKU。** 通常跳过。手机里缺白底图、表内原图又与手机原图完全相同时，可以补入白底图。恢复备份后先核对图片和件数，再处理旧设备。

<details>
<summary><strong>常用操作与数据安全</strong></summary>

- **找一件货**　打开商品库，输入商品名、款式、颜色或 SKU，也能只看「待确认」或「已确认」。点商品可以补充规格、材质、供应商和备注。
- **安静启动**　首页右上角「设置」可以关闭启动快门声。开启时仍遵循手机静音、振动和勿扰设置。启动动画可以点按跳过，也会遵循系统的减少动态效果偏好。
- **保护本地数据**　商品和图片保存在应用本地。卸载、清除数据或换机前请「导出全部」。完整表中可能含供应商和采购价，分享前请核对。
- **区分安装包**　正式版包名为 `cn.shelfkit.app`，调试版为 `cn.shelfkit.scan`，两者数据独立。早期测试包可能与调试版同包名。签名不同无法直接覆盖，先备份再换版本。

</details>

## 可选的 AI 功能

**免费云端模式**　默认开启。直接录视频或导入照片即可识别，无需账号、订阅和密钥。每张视频抽帧消耗一次识别次数。每日按北京时间零点重置，每个公网 IP 60 次识别、10 次生图，全站 300 次识别、50 次生图。请求发送后即占次数。图片会通过 HTTPS 发往 cpa.heang.top 的扫货册服务，再交给模型处理。关闭免费云端识别，保持第三方密钥为空，可手动框选。

**其他服务商**　在首页打开 **设置 → 自带第三方 AI（可选）**。填入服务商提供的完整 HTTPS 地址、视觉模型 ID 和 API Key。第三方服务可能产生费用。

| 功能 | 怎么用 | 先了解这些 |
| --- | --- | --- |
| 自动识别 | 直接拍照或选视频 | 每张照片或抽帧单独请求，尝试提取商品位置、款式和颜色。拿货价由你填写，识别失败可改为手动框选 |
| 生成白底图 | 免费模式默认开启，商品库可一键补齐 | 后台同时处理最多两张，可继续填价。点「白底图队列」可暂停、继续、重拍或重试。完成后主图自动更新，原图保留。请核对颜色、标识和配件 |
| 批量处理 | 商品库 → 多选 | 分享图片、删除、生成白底图，或导出建站包（CSV 与 JPEG，售价留空，不含采购价） |

**第三方传输与费用**　使用第三方 AI 时，相应照片、视频抽帧或裁图会发送给你配置的服务商，可能按请求计费。应用保存接口地址和模型名，第三方密钥默认仅在本次使用。勾选「在本机记住密钥」后，应用通过 Android Keystore 加密保存并绑定完整接口地址。可在同一处删除。请勿把密钥写进网址、截图或问题反馈。

<details>
<summary><strong>服务商接口需要支持什么？</strong></summary>

识别地址示例为 `https://api.example.com/v1/chat/completions`，请替换为手机可访问的真实地址。示例域名不能直接使用，手机上的 `localhost` 也不会指向电脑。

- 视觉接口需兼容 OpenAI 聊天格式，支持内联 `image_url` 和 JSON 文本输出。商品框的横纵坐标按图片宽高分别归一化到 0–1000。
- 第三方白底图功能在同一前缀下调用 `/images/edits`，请求模型名为 `gpt-image-2.5`，需要 multipart 图片输入与 `b64_json` 输出。不同服务商的模型名和支持范围可能不同。

</details>

## 本地开发

Windows 上准备 PowerShell 7、JDK 17、Android SDK Platform 35 和 Build Tools 35.0.0。设置 `ANDROID_HOME`，把 JDK 的 `bin` 加入 `PATH`，然后在仓库根目录运行

```powershell
./build.ps1
```

输出为 `ShelfKit-debug.apk`。前端回归测试使用本机 Chrome、Python 和模拟接口，不需要付费服务。

```powershell
python -m pip install playwright pillow
python test.py
python test_ui.py
javac -encoding UTF-8 --release 8 -d out/pause-check PhotoQueue.java PhotoQueueTest.java
java -cp out/pause-check cn.shelfkit.scan.PhotoQueueTest
```

<details>
<summary><strong>代码入口与独立签名</strong></summary>

| 文件 | 职责 |
| --- | --- |
| [Main.java](Main.java) · [Shutter.java](Shutter.java) | Android 系统相机、文件选择、按需抽帧、网络请求和本地快门声 |
| [PhotoJobs.java](PhotoJobs.java) · [PhotoQueue.java](PhotoQueue.java) · [assets/goods.js](assets/goods.js) | 白底图任务、暂停与恢复、单件重拍 |
| [assets/index.html](assets/index.html) | 商品录入、IndexedDB、核对与 Excel 读写 |
| [assets/app.css](assets/app.css) · [assets/intro.js](assets/intro.js) | 界面样式、启动动效和新手练习 |
| [docs](docs/) | GitHub Pages 静态页面和可导出 Excel 的样例 |

### 应用内更新

点首页右上角齿轮进入设置。「自动更新」默认开启，启动时复用 24 小时内的检查结果，有新版时仅在非计费网络预下载。齿轮上的小点表示有可用更新。关闭后不再自动检查或下载，随时可以在设置中点「检查更新」。安装交给 Android 确认，首次安装可能要允许扫货册安装应用。更新不会主动清空商品，请勿卸载旧版。

发布者需提高 AndroidManifest.xml 的 versionCode 和三段式 versionName，使用同一签名打包。GitHub 正式 Release 使用与 versionName 一致的 vX.Y.Z 标签，将文件命名为 ShelfKit.apk，更新说明使用编号列表，每一行只写一项用户能感知的变化。应用检查 GitHub 的 SHA-256 摘要、文件长度、包名、版本及签名。使用其他仓库发行时，请同步调整 [Updates.java](Updates.java) 中的 REPO。

独立发行时准备自己的单密钥签名库，通过环境变量 `SHELFKIT_KEYSTORE` 和 `SHELFKIT_STORE_PASS` 指定路径与密码，运行 `./build.ps1 -Release`，生成 `ShelfKit.apk`。请勿提交签名库或密钥。自行签名的 APK 无法覆盖其他签名的同包名应用。

</details>

## 许可

原创代码采用 [MIT](LICENSE)。[ExcelJS 4.4.0](https://github.com/exceljs/exceljs) 使用 [MIT 许可](assets/LICENSE)，[Noto Sans SC 字体子集](https://github.com/google/fonts/tree/main/ofl/notosanssc) 使用 [OFL 1.1](assets/OFL.txt)。模型与 AI 服务不随代码分发。


### 拍照与后台任务

尽量正对一面墙，等画面清晰后拍照。识别会对照原图跳过高度相似的商品，仍可能漏判或误判。填价时可补录或删除重复项。

免费模式在本机保存白底图队列，由 Android 联网调度。断网、省电或强行停止可能暂停，重新打开可查看进度。导出时未生成的商品使用实拍图。第三方接口生图需保持前台。启动音跟随媒体音量，静音时不播放。


**暂停与重拍**　在商品库或价格表里打开白底图队列，点「暂停生成」。暂停后不再上传新照片，已经提交的最多两张可能会完成。重新打开应用仍会保持暂停，点「继续生成」才会处理剩余照片。暂停只影响免费模式的后台白底图队列。

在队列中点缩略图或「重拍」，对准这一件商品拍照。选「只用新照片」会换掉主图并移除这件商品的旧任务，选「换图并排队」会在队列继续后再处理。取消重拍保留原来的照片和任务。重拍沿用原商品的 SKU、款式、价格和备注。
