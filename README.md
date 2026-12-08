# 桌面一览 · DeskGlance

一个受 Pixel「At a Glance」启发的 Android 单行桌面小组件。左侧点开日历，右侧点开天气；可调字号、字重、阴影和中英文显示。

## 日程显示

在「桌面日程」中打开日历访问，再设置会议开始前多久显示、开始后保留多久。0.15 新增「会议开始后保留」，可设 0～240 分钟或保留到会议结束。会议提前结束时，按日历里的结束时间切回天气。后台刷新时机受 Android 系统调度影响。

## 构建

需要 JDK 17、Python 3、`zip` 和 Android SDK（API 35 与对应 Build Tools）。`build.sh` 构建 APK 并运行显示、天气刷新节奏、阴影和离线地区查找测试。

```sh
export BUILD_TOOLS="$ANDROID_HOME/build-tools/35.0.0"
export ANDROID_JAR="$ANDROID_HOME/platforms/android-35/android.jar"
bash build.sh
```

构建前把本地的 `china-weather-regions.bin` 放在 `assets/`。如果已有使用同一资产格式的 0.15 APK，可用 `unzip -p DeskGlance-0.15.apk assets/china-weather-regions.bin > assets/china-weather-regions.bin` 提取供本地打包；也可用 `scripts/pack_china_weather_regions.py` 从有权使用的省级输入文件生成，文件名为 `11.json`、`12.json` 等，格式及来源见 `assets/china-weather-sources.txt`。全国边界数据与含该数据的 APK 不随仓库公开发布。上海区界数据按 [ODbL 1.0](https://opendatacommons.org/licenses/odbl/1-0/) 分发，署名见 `assets/shanghai-source.txt`。

产物为 `out/DeskGlance-0.15.apk`。脚本首次构建会在本地生成测试签名；如需覆盖已安装的版本，须沿用它原本的签名。
