# Kitty Keyboard

<img alt="Logo" src="graphics/icon.webp" width="120" />

Kitty Keyboard 是 [Fossify Keyboard](https://github.com/FossifyOrg/Keyboard) 的分支，加入了多種中文輸入法、英文自動修正與輸入預測。由 KittyRole 維護，目標是做出安全、開源、完全離線的應用程式。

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

### 🀄 其他中文輸入法

| 輸入法 | 地區 | 說明 |
|---|---|---|
| 注音 | 台灣 | 見上方 |
| 拼音 | 台灣（繁體）、中國（簡體） | 整句輸入，詞庫來自 [rime-luna-pinyin](https://github.com/rime/rime-luna-pinyin) |
| 粵拼 | 香港 | 整句輸入，詞庫來自 [rime-cantonese](https://github.com/rime/rime-cantonese) |
| 倉頡 | 台灣、香港、中國 | 支援單字與詞組（依 Rime 的規則取碼），碼表來自 [rime-cangjie](https://github.com/rime/rime-cangjie) |
| 筆畫 | 台灣、香港、中國 | 以五種筆畫輸入單字，碼表來自 [rime-stroke](https://github.com/rime/rime-stroke) |

- 字詞頻率參考 [rime-essay](https://github.com/rime/rime-essay)
- **選字記憶**：注音、拼音、粵拼會記住您選過的字詞，下次優先顯示；久未使用的記錄會逐漸淡出（約每 14 天減半）。記錄只存在裝置上

### ✨ 輸入預測

- **按鍵預測**：依照目前輸入的內容，加大下一個可能按鍵的觸控範圍，減少打錯字；按鍵外觀不變
- **英文單字建議**：在英文鍵盤上提供單字補完，點選即可取代目前的單字。密碼、網址與電子郵件欄位不會顯示建議
- **英文自動修正**：輸入空白或標點時自動修正拼錯的單字；修正後立刻按退格可還原，並記住該單字不再修正
- **下一個單字預測**：打完一個單字後，依您的輸入習慣與常用字建議下一個單字
- **智慧輸入設定**：在設定的「智慧輸入」分區，可針對每個已啟用的鍵盤分別開關預測文字、自動修正與個性化學習，並檢視或刪除已學習的字詞
- **無痕模式**：在要求不學習輸入內容的欄位（例如瀏覽器的無痕分頁）中，不記錄任何中英文輸入習慣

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
- 拼音、倉頡、筆畫詞庫：衍生自 Rime 的 rime-luna-pinyin、rime-cangjie、rime-stroke 與 rime-essay（LGPL-3.0）
- 粵拼詞庫：衍生自 rime-cantonese（CC BY 4.0）
- 各詞庫的授權與來源版本，詳見 `app/src/main/assets/language/chinese/` 下各資料夾的 `LICENSE` 與 `SOURCE`
- 英文單字表：衍生自 [FrequencyWords](https://github.com/hermitdave/FrequencyWords)（CC BY-SA 4.0），詳見 [`app/src/main/assets/language/english/LICENSE`](app/src/main/assets/language/english/LICENSE)

感謝 [Fossify](https://github.com/FossifyOrg) 、[OpenVanilla](https://github.com/openvanilla) 與 [Rime](https://github.com/rime) 的開源成果。
