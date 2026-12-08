# Fossify Keyboard

> [!NOTE]
> 本專案是 [Fossify Keyboard](https://github.com/FossifyOrg/Keyboard) 的中文輸入分支。下方商店連結為原版，不含以下功能；
> 請到本專案的 [Releases](https://github.com/CatTimothy/fossify-keyboard-chinese/releases) 下載 APK。

## 本分支的特色

與原版 Fossify Keyboard 相比，本分支新增：

- **⌨️ 注音輸入與選字：** 新增「中文（繁體）注音」鍵盤配置，以 Kotlin 移植 [McBopomofo（小麥注音）](https://github.com/openvanilla/McBopomofo) 的詞庫與 Gramambular 語句組字引擎，自動選出最可能的整句，並可點選候選字詞修正。
- **🔤 類 Gboard 候選列：** 鍵盤上方上排顯示注音、下排顯示組字結果（粗體）與候選字；組字不會寫入輸入框，點選整句或候選字才送出，不會自動上字。
- **🔗 聯想詞：** 送出文字後提示可能接續的詞語。
- **🔁 連續輸入注音：** 可直接連打如「ㄨㄨ」，無法接在目前音節後的符號會自動開始新音節。
- **⌫ 逐一刪除注音：** 退格鍵一次只刪一個注音符號，已組好的音節也會拆回注音繼續修改。
- **🎯 預測與動態判定區：** 依注音音節與英文單字預測下一個按鍵，擴大可能按鍵的觸控判定範圍以減少誤觸；英文鍵盤另有單字建議（字表來自 FrequencyWords，CC BY-SA 4.0）。Debug 版會在鍵盤上顯示預測機率。
- **📦 簽章 APK：** 推送 `v*` 版本標籤時，CI 會執行測試並發布以正式金鑰簽章的 release 與 debug APK。

所有轉換與預測皆在本機離線完成，不需網路權限。


<img alt="Logo" src="graphics/icon.webp" width="120" />

<a href="https://play.google.com/store/apps/details?id=org.fossify.keyboard"><img alt='Get it on Google Play' src='https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png' height=80/></a> <a href="https://f-droid.org/packages/org.fossify.keyboard/"><img src="https://fdroid.gitlab.io/artwork/badge/get-it-on-en.svg" alt="Get it on F-Droid" height=80/></a> <a href="https://apt.izzysoft.de/fdroid/index/apk/org.fossify.keyboard"><img src="https://gitlab.com/IzzyOnDroid/repo/-/raw/master/assets/IzzyOnDroid.png" alt="Get it on IzzyOnDroid" height=80/></a>

Introducing Fossify Keyboard – your go-to solution for effortless and efficient typing. Experience a seamless typing experience designed to cater to all your needs, whether chatting with friends or inserting texts, numbers, or symbols.

**📶 OFFLINE FUNCTIONALITY:**    
Fossify Keyboard operates entirely offline without internet permission, allowing you to use it anytime, anywhere, without needing an internet connection. This also provides you with more privacy, security, and stability compared to other keyboards that connect to the internet.

**🌐 MULTIPLE LANGUAGES AND LAYOUTS:**    
Choose from a wide variety of languages and keyboard layouts. Fossify Keyboard supports multiple languages, making it easy for you to switch and type in your preferred language effortlessly.

**📋 HANDY CLIPBOARD:**    
Create clips and pin frequently used ones for easy access. This feature allows you to insert your most-used texts quickly, saving you time and effort.

**📳 CUSTOMIZABLE SETTINGS:**    
Tailor your typing experience by toggling vibrations, popups on key presses, and selecting your preferred language from the list of supported ones. Personalize your keyboard settings to suit your preferences.

**🌙 MATERIAL DESIGN AND DARK THEME:**    
Enjoy a sleek, modern design with a default dark theme. Fossify Keyboard offers a visually appealing and comfortable user experience, making typing a pleasure.

**🔒 PRIVACY AND SECURITY:**    
Your privacy is our top priority. Fossify Keyboard does not collect or share any user information with third parties. Experience peace of mind knowing your typing activity remains private and secure.

**🎨 CUSTOMIZABLE COLORS:**    
Personalize your keyboard with customizable colors. Fossify Keyboard allows you to choose and adjust colors to match your style and preferences.

**🌐 OPEN-SOURCE TRANSPARENCY:**    
Fossify Keyboard is fully open-source, providing you with transparency and security. You have access to the source code for audits, ensuring a trustworthy and reliable typing tool.

Experience typing like never before – efficient, personalized, and secure. Download Fossify Keyboard now and elevate your typing experience.

➡️ Explore more Fossify apps: https://www.fossify.org    
➡️ Open-Source Code: https://www.github.com/FossifyOrg    
➡️ Join the community on Reddit: https://www.reddit.com/r/Fossify    
➡️ Connect on Telegram: https://t.me/Fossify    

<div align="center">
<img alt="App image" src="fastlane/metadata/android/en-US/images/phoneScreenshots/1_en-US.png" width="30%">
<img alt="App image" src="fastlane/metadata/android/en-US/images/phoneScreenshots/2_en-US.png" width="30%">
<img alt="App image" src="fastlane/metadata/android/en-US/images/phoneScreenshots/3_en-US.png" width="30%">
</div>


