# plugin-coverImage

Halo 文章封面生成插件，支持 AI 图像生成与提示词优化、可视化封面设计、随机图库和文章首图。

当前版本 **1.4.0**，需要 **Halo 2.27.0+**，并安装启用 **Halo AI Foundation 1.x**。
从 1.1.x 升级时，请将原来直接配置的模型供应商、API 地址和密钥迁移到 AI Foundation；旧的 CodeSphere / 火山方舟配置不再读取。

## 功能特性

| 功能 | 说明 |
| --- | --- |
| AI 生成 | 使用 Halo AI Foundation 的图像模型生成封面或底图，底图可叠加标题、副标题、系列名和 Logo |
| AI 优化提示词 | 使用文本模型优化绘图描述，结果填回输入框供编辑，支持撤销本次优化 |
| 可视化设计 | 编辑左右标题、字号、粗细、描述、SVG / 附件图标和渐变背景，可下载图片或直接使用 |
| 随机图库 | 选择栗次元随机图或风景，为文章快速配图 |
| 正文选图与裁剪 | 选择正文中的任意图片，调整封面比例和裁剪位置后再应用 |
| 分类封面规则 | 发布或批量补齐时按分类使用正文首图、标题模板或分类默认图 |
| 批量补齐 | 筛选无封面的文章，查看处理进度和失败原因，重试失败项 |

## 快速使用

1. 安装并启用 [Halo AI Foundation](https://github.com/halo-dev/plugin-ai-foundation) 和本插件。
2. 在「插件 → 封面图 → 基本设置」中选择附件存储策略并保存。
3. 编辑并保存文章，点击编辑器工具栏中的「封面生成工具」。
4. 选择生成方式，在「封面预览」中确认比例和裁剪位置，再点击「应用封面」。应用成功后也可以「插入正文」。

AI 图像生成需要可用的图像模型，提示词优化需要文本模型。供应商、API Key 和模型启用状态统一在 AI Foundation 中管理；选择模型时留空则使用对应的默认模型。随机图、首图和手工设计无需调用 AI 模型。

## 功能截图

以下截图来自 Halo 2.27 后台的真实操作。图像模型名称取决于你的 AI Foundation 配置，安装插件不会自动添加截图中的模型。

### AI 图像生成

选择可用的图像模型，按模型能力调整尺寸或比例，并设置风格与本次提示词。生成素材来自已保存文章的标题和清理格式后的内容摘要。

![从 AI Foundation 选择图像生成模型](docs/screenshots/ai-models.jpg)

生成过程中保持页面打开，面板显示状态和耗时。选中「生成底图，手动排版」后，可编辑预填的文章标题和摘要、切换版式并添加 Logo。当前编辑会话里可点击「继续排版底图」重复使用生成的底图。

![AI 封面的结果预览](docs/screenshots/ai-result.jpg)

### AI 优化提示词

选择文本模型并点击「AI 优化提示词」，结合文章内容、当前提示词、尺寸和风格生成绘图描述。优化后可以继续编辑或撤销。点击「生成预览」或「生成底图」时才会调用图像模型。

截图环境尚未配置文本模型，因此展示实际的配置提示；配置文本模型后即可使用，失败时会保留原提示词。

![提示词优化入口及缺少文本模型时的配置提示](docs/screenshots/prompt-optimizer.jpg)

### 可视化封面设计

在 1200 × 630 画布中调整文字、图标和背景。点击「下载图片」保存 PNG，或点击「预览封面」进入应用流程。

![可视化编辑封面的标题、描述、图标和渐变背景](docs/screenshots/custom-editor.jpg)

### 随机图库

选择「栗次元随机图」或「风景」，点击「获取随机图」，成功后可预览并插入正文。

![选择栗次元随机图或风景图库](docs/screenshots/random-sources.jpg)

![实际获取的风景封面及生成成功预览](docs/screenshots/generation-result.jpg)

### 正文选图

打开封面生成工具中的「正文图片」，选择图片后可保留原图比例，或改用分享卡片、16:9 和 1:1 并调整裁剪位置。浏览器无法直接读取的外链图片需要先保存正文，随后由 Halo 获取图片供预览。

![将正文图片设为封面后的预览](docs/screenshots/first-image-result.jpg)

### 分类规则与批量补齐

在「插件 → 封面图 → 分类封面规则」按顺序设置分类、首选来源和默认封面。文章属于多个分类时，使用列表中的第一条匹配规则。优先来源失败时使用所选的分类默认封面。

在控制台「封面管理」按分类查找无封面的文章，勾选后点击「补齐选中」。进度区会显示逐篇结果并提供失败项重试。也可以从文章列表的操作菜单单独「补齐封面」。

需要让其他编辑使用这些工具时，可给对应角色添加「封面图 → 管理文章封面」权限。

分类标题模板使用随插件打包的 Noto Sans SC 字体生成 PNG 图片。 [字体来源](https://github.com/notofonts/noto-cjk/tree/Sans2.004/Sans/SubsetOTF/SC)

### 附件与默认提示词

插件设置保留附件存储组、存储策略和默认提示词。自定义封面与 Base64 格式的 AI 图片需要有效的附件存储策略。

![基本设置中的附件存储组与存储策略](docs/screenshots/settings-storage.jpg)

默认提示词支持 `{title}` 和 `{content}` 占位符。生成面板可以临时修改提示词；留空时使用插件设置中的默认提示词，修改只影响本次生成。

## 文档
详细的图文使用文档：[封面图插件](https://docs.lik.cc/plugins/cover-image/)。

## 图片压缩与自定义接口

在「插件 → 封面图 → 图片压缩与 WebP」开启图片处理，可选择输出 WebP 或保留原格式，设置质量和最大宽度。默认质量 80、最大宽度 1920，小图不放大；填 0 保留原尺寸。先配置附件存储策略，再使用本插件生成、获取或提取封面，处理后的文件会上传为新附件，正文原图不变。

JPEG / PNG / WebP 支持处理，透明背景会保留，JPEG 会按 EXIF 方向旋转。GIF、动态 WebP / APNG 和 SVG 保留原文件。保留原格式且压缩后更大时使用原文件；质量参数影响 JPEG / WebP，PNG 使用无损压缩。单张文件最多 16 MB / 4000 万像素。

在「随机图设置」填写自定义 GET 接口，再在生成面板选择「自定义接口」；也可将它设为默认随机来源，用于发布时补齐封面。

填写地址、返回类型和 JSON 取图路径后，可直接点击「测试接口」，无需先保存。测试会实际获取并验证图片，绿色勾表示通过；失败时悬停错误标记查看原因。测试不会上传附件或修改文章封面。

| 接口返回内容 | 处理方式 |
| --- | --- |
| 图片文件或 302 跳转图片 | 根据文件内容识别格式，保存本次返回的图片，不再次请求随机接口 |
| 纯文本图片地址 | 下载地址对应的图片；支持绝对地址及相对于接口的路径 |
| JSON | 结合响应头和内容识别 JSON，即使服务端误标为纯文本，也会尝试解析 |

JSON 取图路径留空时识别 `url`、`image`、`image_url`、`link` 等常见字段，以及 `data`、`result` 等容器。例如下面的响应会自动读取 `data.url`：

```json
{
  "code": 200,
  "data": {
    "url": "https://example.com/cover.png"
  }
}
```

特殊接口可手动指定路径：

| 响应示例 | JSON 取图路径 |
| --- | --- |
| `{"data":{"asset":"https://example.com/a.jpg"}}` | `data.asset` |
| `{"data":[{"url":"https://example.com/a.jpg"}]}` | `data[0].url` |
| `{"images":["https://example.com/a.jpg","https://example.com/b.jpg"]}` | `images`，随机取一项 |

还支持 `$.data.url` 和 JSON Pointer `/data/0/url`。若同一对象中识别出多个不同地址，接口会提示指定路径；路径不存在、内容不是图片或 JSON 无效时会显示具体错误。图片直出模式需要附件存储策略，以保存这次随机结果。

## 交流群
![QQ群](https://www.lik.cc/upload/QQ%E7%BE%A4.png)

## 开发环境

插件开发的详细文档请查阅：<https://docs.halo.run/developer-guide/plugin/introduction>

所需环境：

1. Java 21
2. Node 22.12+
3. pnpm 9
4. Docker (可选)

克隆项目：

```bash
git clone git@github.com:acanyo/plugin-coverImage.git

# 或者当你 fork 之后

git clone git@github.com:{your_github_id}/plugin-coverImage.git
```

```bash
cd path/to/plugin-coverImage
```

### 运行方式 1（推荐）

> 此方式需要本地安装 Docker

```bash
# macOS / Linux
./gradlew pnpmInstall

# Windows
./gradlew.bat pnpmInstall
```

```bash
# macOS / Linux
./gradlew haloServer

# Windows
./gradlew.bat haloServer
```

执行此命令后，会自动创建一个 Halo 的 Docker 容器并加载当前的插件，更多文档可查阅：<https://docs.halo.run/developer-guide/plugin/basics/devtools>

### 运行方式 2

> 此方式需要使用源码运行 Halo

编译插件：

```bash
# macOS / Linux
./gradlew build

# Windows
./gradlew.bat build
```

修改 Halo 配置文件：

```yaml
halo:
  plugin:
    runtime-mode: development
    fixedPluginPath:
      - "/path/to/plugin-coverImage"
```

最后重启 Halo 项目即可。

## 致谢

感谢以下开发者的贡献和支持：

- [困困鱼](https://wwww.kunkunyu.com) - 提供了宝贵的建议
- [柳意梧情](https://blog.muyin.site) - 提供了技术支持

## 许可证

本项目采用 GPL-3.0 许可证 - 查看 [LICENSE](LICENSE) 文件了解详情
