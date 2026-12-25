# JJken GitHub 备份/发布：小白操作步骤

这份指南配合 `JJken-GitHub-ready.zip` 使用。压缩包里是已经挑好的项目文件：源码、说明、截图、旧版归档、Gradle 配置。**不包含** `build` 缓存、`local.properties`、任何签名密钥、密码或 API Key。

> 我没有你的 GitHub 账号，不会替你登录或上传。下面全部在浏览器里操作，不需要安装 Git。

## 一、先准备要上传的东西

1. 把 `JJken-GitHub-ready.zip` 解压到桌面，得到一个文件夹 `JJken-Widget-GitHub`。
2. 打开文件夹，确认里面第一眼能看到 `.gitignore`、`app`、`README.md`、`gradle`、`previews`、`archive` 等。
3. **不要解压或上传** `%USERPROFILE%\.android\debug.keystore`。它在 zip 外面，正常操作不会碰到。
4. 安装包是另一个文件：桌面 `APP\JJken-Widget-v3.2.apk`，稍后单独上传到 Releases，不放进源码列表。

## 二、建一个私有仓库

1. 用电脑浏览器打开 [github.com](https://github.com) 并登录你的账号。
2. 右上角 `+` → **New repository**（新建仓库）。
3. 推荐填写：
   - Repository name：`JJken-Widget-Calendar`（名字可自定）
   - Description：`JJken 桌面日历 · 只读系统日历月历小组件（自用备份）`
   - 可见性：选 **Private**（私有）。只给自己备份，不需要公开。
4. **不要勾** Add a README、Add .gitignore、Choose a license，因为解压包里已经有 README 和 .gitignore，避免冲突。
5. 点绿色 **Create repository**。

## 三、把源码上传进仓库

1. 刚建好的仓库是空的，页面会有 **uploading an existing file**（上传现有文件）链接，点它。如果已经进到仓库主页，就点 **Add file → Upload files**。
2. 打开桌面的 `JJken-Widget-GitHub` 文件夹，按 `Ctrl+A` 选中里面的**所有内容**（包括 `.gitignore`、`app`、`archive` 等），不要把外面的 `JJken-Widget-GitHub` 文件夹本身拖进去。
3. 把选中的内容拖到 GitHub 页面中间的虚线框里（或点 `choose your files` 选择）。等待所有文件上传完成，列表会显示很多文件。
4. 页面下方 Commit message 填：`备份 JJken v3.2：只读系统日历月历小组件`
5. 点绿色 **Commit changes**（提交更改）。
6. 回到仓库首页检查：根目录应看到 `README.md`、`app`、`previews`、`archive`、`gradle` 等；点进 `app/src/main/java/com/jjken/calendar` 能看到 Kotlin 源码。

> 如果浏览器拖拽文件夹不好用，先只拖顶层文件和 `app`、`gradle`，成功后再分批拖 `previews`、`archive`。也可以以后装 GitHub Desktop，但你不是必须装。

## 四、把 APK 放进出下载页（Releases）

源码上传完成后，安装包不要塞进源码列表，放到 Releases 更合适：

1. 在仓库首页右侧找 **Releases** → **Create a new release**（或 **Draft a new release**）。
2. `Choose a tag` 输入 `v3.2` → 点创建这个标签。
3. Release title 填：`JJken 桌面日历 v3.2（只读系统日历小组件）`。
4. Describe this release 可以从仓库里的 `RELEASE_NOTES.md` 复制粘贴。
5. 找到 **Attach binaries by dropping them here or selecting them**，选择根目录的 `JJken-Widget-v3.2.apk` 上传。APK 约 12 MB，等它显示上传完成。
6. 核对 tag 是 `v3.2`、附件是 `JJken-Widget-v3.2.apk`，点 **Publish release**。
7. 以后换手机或重装：打开仓库 → Releases → v3.2 → Assets 下载 APK 即可。私有仓库要先登录你的 GitHub 账号才能下载。

旧版 `archive\JJken-v1.0.apk`、`archive\JJken-v2.0.apk` 如果想作为附件留档，可以再建一个 Release，例如标签 `archive-v1-v2`，标题写「旧版本地日历归档」，把两个旧 APK 拖进去发布；旧版只是留档，不要再当日常版安装。

## 五、怎么保密（记住这几条就够）

1. **准备的这个 zip 里没有签名密钥。** 签名密钥在你的用户目录 `.android\debug.keystore`，不在项目文件夹里；不要把它拖到浏览器、不要截图发出、不要上传普通 GitHub 文件或 Releases。
2. `.gitignore` 已加入 `*.keystore`、`*.jks`、`*.p12`、`*.pem`、`*.key`、`*.pk8`、`keystore.properties`、`secrets.properties`、`.env` 等，防止以后用 Git 时误传。但 `.gitignore` 不是保险箱，**自己不上传才是根本**。
3. **Private（私有）仓库不等于给密钥加密**。想额外备份密钥，要先用强密码做成加密压缩包，再上传密文；密码单独放密码管理器或离线记下，不要写在同一份文件里。
4. GitHub 账号开两步验证，保存恢复码，不要把密码、验证码、Token 发给任何人（包括我）。
5. 如果只是自用备份，仓库选 Private 就够了。以后想公开源码，随时可在 Settings → General → Danger Zone → Change visibility 改成 Public；公开前再检查 `previews` 里有没有你不想公开的真实日历内容（这份 zip 的截图都是临时测试日程）。
6. 更新 App 后重新备份时，别把 `app/build`、`build`、`.gradle`、`local.properties` 上传；每次发新 APK，新建/编辑一个 Release 并换新 tag，例如 `v3.3`。

## 六、以后我改完软件，你要更新哪些文件？

- 源码改动：重新上传/替换 `app/src` 等改动文件，或者在仓库页面手动编辑。
- 新的 APK：在 Releases 里新建下一个版本并上传附件，不要覆盖旧 tag 的附件，旧版本更好追溯。
- 不要把 `JJken-GitHub-ready.zip` 本身当作唯一备份；它的内容就是仓库里的源码。你本地也保留一份 APK 和项目文件夹即可。
