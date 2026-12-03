** 本项目完全由AI开发


## 华农课表 · SCAU Schedule

给华农校友用的 Android 课表。打开就能看今天在哪里上课，下次打开时即使没有网络，也能查看已同步的课表。本项目由GPT和Gemini开发，与学校教务系统独立。

**[下载 Android 安装包](https://github.com/kgs-ye/SCAUSchedule/releases/latest/download/SCAUSchedule.apk)** · [版本记录](https://github.com/kgs-ye/SCAUSchedule/releases) · [反馈问题](https://github.com/kgs-ye/SCAUSchedule/issues)

支持 Android 7.0 及以上。首次打开会显示示例课表，可以先看看效果。

## 第一次同步

1. 点首页右上角「同步」，按当前网络选择校内教务或校外 WebVPN。
2. 在学校网页登录，进入个人课表页面，点「一键提取课表」。
3. 返回首页核对周次和教室。周次有偏差时，打开右上角「⋯」，选择「校准当前周次」。

## 平时怎么用

- **看本周**　课程卡片显示课名和教室，时间线标出今天的上课进度。周末没课时自动显示五列，也可以手动展开。左右滑动可切周，点周次标题可直接跳周。
- **改课程**　点一门课就能查看教师和上课周次，再点「编辑课程」可改时间、教室等信息。新增课程和自选课程颜色都在「⋯」里。
- **桌面看课**　在安卓桌面的小组件列表里添加「华农今日课表」。晚上 19 点后，若当天已无剩余课程，小组件会显示明日安排。
- **保存长图**　在「⋯」里将所选周导出为完整七天的 PNG，方便发给同学。
- **查成绩**　在「⋯」里进入成绩查询，可按学期筛选，查看学分和加权 GPA。课表和成绩缓存在本机。

## 从源码构建

准备 JDK 17、Android SDK Platform 34 和 Build Tools 34.0.0，Windows 下请把项目放在纯英文路径（例如 C:\src\SCAUSchedule）。在项目根目录运行：

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

macOS 或 Linux 使用 `./gradlew`。可安装的本地调试包在 `app/build/outputs/apk/debug/app-debug.apk`。公开发行的安装包放在 GitHub Releases。

反馈同步问题时，请注明手机系统版本、校内或校外网络，以及停在哪一步；截图请遮住姓名、学号和成绩。
