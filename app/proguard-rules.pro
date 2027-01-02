# release 版本的 R8 規則。
#
# R8 不會加密字串常數，所以這個檔案無法隱藏受管版本的 API key；
# 它只會縮小 APK 並重新命名類別，讓 jadx 的輸出更難讀。
#
# AndroidManifest.xml 中宣告的元件（MainActivity、CapAskAccessibilityService）
# 會由 AGP 自動保留。下方明確的規則只是說明服務名稱是系統契約的一部分，
# 不得重新命名。

-keep class com.clydecole.capask4ui.service.CapAskAccessibilityService { *; }

# 保留可讀的當機堆疊。原始檔名會被替換，但行號會保留；
# 需要 `build/outputs/mapping/release/mapping.txt` 才能反混淆堆疊，
# 而它每次 release 建置都會被覆寫，所以請與每個 APK 一起封存。
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
