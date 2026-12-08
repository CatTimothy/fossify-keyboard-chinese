# Kitty Keyboard

<img alt="Logo" src="graphics/icon.webp" width="120" />

Kitty Keyboard 是 [Fossify Keyboard](https://github.com/FossifyOrg/Keyboard) 的分支，加入了注音輸入法與輸入預測。由 Kitty Software 維護，目標是做出安全、開源、完全離線的應用程式。

## 下載

到本倉庫的 [Releases](../../releases) 下載最新的 APK：

- `kitty-keyboard-<版本>.apk`：一般使用版本
- `kitty-keyboard-<版本>-debug.apk`：除錯版本，會在按鍵上顯示預測機率

兩者都以同一把金鑰簽署。

## 特色功能

### ⌨️ 注音輸入

- 標準的注音鍵盤
- 整句選字：依 [McBopomofo（小麥注音）](https://github.com/openvanilla/McBopomofo) 的詞庫自動轉換成最可能的詞組
- 鍵盤上方顯示注音與轉換結果，可點選候選字詞修正
- 送出後顯示聯想詞，接著打下一個詞更快
- 退格一次只刪一個注音符號
- 詞庫每週自動從 McBopomofo 更新

### ✨ 輸入預測

- **按鍵預測**：依照目前輸入的內容，加大下一個可能按鍵的觸控範圍，減少打錯字；按鍵外觀不變
- **英文單字建議**：在英文鍵盤上提供單字補完，點選即可取代目前的單字。密碼、網址與電子郵件欄位不會顯示建議

## 其他功能

- 📶 **完全離線**：不要求網路權限，打字內容不會離開您的裝置
- 🌐 **多種語言與鍵盤佈局**：可在多種語言之間切換
- 📋 **剪貼簿**：建立並釘選常用文字，快速插入
- 📳 **可自訂設定**：震動、按鍵彈出提示、語言清單等
- 🌙 **Material Design 與深色主題**
- 🎨 **可自訂顏色**
- 🔒 **重視隱私**：不收集、也不與第三方分享任何使用者資訊

## 從原始碼建置

需要 JDK 17 與 Android SDK：

```sh
./gradlew assembleFossDebug          # 建置除錯版 APK
./gradlew testFossDebugUnitTest      # 執行單元測試
```

詞庫資料位於 `app/src/main/assets/language/`，產生詞庫的腳本位於 `scripts/language/`。

## 授權

- 程式碼：沿用 Fossify Keyboard 的 [GPL-3.0](LICENSE) 授權
- 注音詞庫：衍生自 McBopomofo 的詞庫資料（MIT 授權），詳見 [`app/src/main/assets/language/chinese/zh-Hant-TW/LICENSE`](app/src/main/assets/language/chinese/zh-Hant-TW/LICENSE)
- 英文單字表：衍生自 [FrequencyWords](https://github.com/hermitdave/FrequencyWords)（CC BY-SA 4.0），詳見 [`app/src/main/assets/language/english/LICENSE`](app/src/main/assets/language/english/LICENSE)

感謝 [Fossify](https://github.com/FossifyOrg) 與 [OpenVanilla](https://github.com/openvanilla) 的開源成果。
