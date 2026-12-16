# 扫货册 ShelfKit

拍一排商品，填拿货价，导出带图 Excel。适用于 Android 10 及以上。

[项目官网](https://rfdiosuao.github.io/ShelfKit/) · [下载 APK](https://github.com/rfdiosuao/ShelfKit/releases/latest/download/ShelfKit.apk) · [所有版本](https://github.com/rfdiosuao/ShelfKit/releases) · [反馈问题](https://github.com/rfdiosuao/ShelfKit/issues)

## 第一次使用

1. 在手机相机里录一段 10 到 20 秒的货架视频。正对商品，慢慢移动，拍清提手和边缘。也可以在扫货册里直接拍照。
2. 打开扫货册，点「导入照片、视频或表格」，选「手机视频」。未配置模型时，在画面上拖出框，点「录入选区」，同一帧能连续录入多件。配置视觉模型后，应用会自动识别款式、颜色并裁图。
3. 录入结束会打开价格表。在浅黄色格子填拿货价，点款式或颜色可以修改。点右上角「导出 Excel」选择保存位置。商品库里的「填价」可随时回到这张表。

每段视频均匀抽取最多 12 帧。遮挡、模糊和重复画面可能导致错识别、漏识别或重复记录。应用会对部分相同属性的商品标记疑似重复，请自行核对。

## 可选的 AI 功能

在首页右上角设置服务商提供的完整 HTTPS 地址，例如 <code>https://api.example.com/v1/chat/completions</code>，并填写视觉模型 ID 和 API Key。示例域名不可直接使用。接口需支持 OpenAI 兼容的聊天格式、内联 image_url 和 JSON 文本输出。电脑上的 localhost 不代表手机可访问的地址。

- **识别商品**。每张照片或视频抽帧单独请求，返回相对于图片宽高归一化到 0–1000 的边框、款式、颜色等属性。价格由用户填写。
- **生成白底图**。从商品库点「白底图」或打开单件商品操作。服务商还需在同一地址前缀提供 /images/edits，支持 gpt-image-2.5、multipart 图片输入和 b64_json 输出。模型名称由服务商定义，部分接口不支持。
- **选择风格**。「电商棚拍」可以补全形状和调整视角，「保留原貌」尽量贴近原图。请对照实物核实配件、标识和颜色。批量生成最多同时请求 3 张，已生成的会跳过。自动出图开关每次启动默认关闭。

## 数据与备份

商品记录和图片保存在应用本地。调用 AI 时，照片、抽帧或裁图会发给你选择的服务商，可能产生费用。应用保存服务地址与模型名，密钥仅在当前页面运行期间使用。不要把密钥放进地址、截图或问题反馈中。

「填价」导出精简价格表。要保留备注、供应商、确认状态及原图与白底图，请在商品库选择「Excel → 导出全部」。导入首个工作表，文件上限 24 MB，支持按行锚定的 JPEG、PNG。重复 SKU 通常跳过，原图一致时可补入缺失的白底图。导入不会批量覆盖手机里已有的价格。

公开发行包名为 `cn.shelfkit.app`，与早期测试包 `cn.shelfkit.scan` 并存。换版本时先在旧应用导出全部，再在新版导入。卸载前请备份。

## 本地开发

使用 Windows、PowerShell 7、JDK 17、Android SDK Platform 35 和 Build Tools 35.0.0。设置 ANDROID_HOME，并将 JDK 的 bin 目录加入 PATH。在仓库根目录执行

```powershell
./build.ps1
```

调试包为 ShelfKit-debug.apk。独立发行时准备自己的单密钥签名库，通过环境变量 SHELFKIT_KEYSTORE 和 SHELFKIT_STORE_PASS 指定路径与密码，然后执行 `./build.ps1 -Release`。生成的 ShelfKit.apk 使用你自己的签名，不能直接覆盖其他签名的同包名应用。

前端回归测试需要 Python 和本机 Chrome，不调用付费服务。

```powershell
python -m pip install playwright pillow
python test.py
```

Main.java 负责相机、选取文件、视频抽帧和网络请求。assets/index.html 包含本地界面、IndexedDB 数据和 Excel 处理。docs 是 GitHub Pages 静态站点。

## 许可

原创代码采用 [MIT](LICENSE)。[ExcelJS 4.4.0](https://github.com/exceljs/exceljs) 使用 [MIT 许可](assets/LICENSE)，[Noto Sans SC 字体子集](https://github.com/google/fonts/tree/main/ofl/notosanssc) 使用 [OFL 1.1](assets/OFL.txt)。AI 服务和模型不随代码分发。
