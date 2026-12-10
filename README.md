# Photo (Android)

Kotlin + Jetpack Compose, Android 8.0 (API 26) ขึ้นไป

## วิธีรัน
1. แตก zip แล้วเปิดโฟลเดอร์ PhotoApp ด้วย Android Studio (Ladybug 2024.2 ขึ้นไป)
2. รอ Gradle Sync (ครั้งแรกต้องต่อเน็ต และต้องมี Android SDK 35)
3. เปิด USB debugging บนมือถือ เสียบสาย แล้วกด Run
4. เมื่อแอปขอสิทธิ์ ให้เลือก "อนุญาตทั้งหมด" เพื่อเห็นรูปทุกรูป

สร้างไฟล์ APK: เมนู Build > Build APK(s)

## การใช้งานใหม่ (1.1)
- กดค้างแล้วลากเพื่อเลือกหลายรูป ลากใกล้ขอบจอเพื่อเลื่อนอัตโนมัติ
- จีบสองนิ้วเพื่อปรับ 2-6 รูปต่อแถว (หน้า Library และหน้ารายการของวัน/อัลบั้ม)
- แชร์ได้ครั้งละไม่เกิน 500 รายการ
- ลบได้บน Android 11 ขึ้นไป (ครั้งละไม่เกิน 2000 รายการ) ระบบจะถามยืนยันก่อน
- แนะนำให้ทดลองลบกับรูปที่ไม่สำคัญก่อน

## เพิ่มใน 1.2
- หน้าดูรูป: ปุ่มย้อนกลับ และแถบ Edit / Info / Favorite / Delete / Share แตะรูปเพื่อซ่อนหรือแสดง
- Edit เปิดแอปแก้ไขในเครื่อง, Favorite และ Delete ใช้ได้บน Android 11 ขึ้นไป
- แถบโปร่งแสง 20% (ไม่มีเบลอพื้นหลัง)
- แอนิเมชันตอนเปลี่ยนจำนวนคอลัมน์ และตอนแสดง/ซ่อนปุ่ม

## สถานะ
โค้ดชุดนี้ยังไม่ได้ build หรือทดสอบบนอุปกรณ์ (ตรวจเฉพาะ syntax และ XML)

## ฟีเจอร์แก้ไขรูป (v1.3)
- ปุ่ม Edit ในหน้าดูรูป: Adjust (Auto/Brightness/Contrast/Saturation/Warmth/Crop), Filters (มีภาพตัวอย่าง + Custom บันทึกชื่อได้), Rotate, Watermark
- ลายน้ำมีเฉพาะสิ่งที่ผู้ใช้ใส่เอง: รูป ข้อความ วันที่ เวลา สถานที่
- กด Done แล้วเลือก "บันทึกเป็นรูปใหม่" (Android 10+) หรือ "แก้ไขรูปเดิม" (Android 11+, JPEG/PNG)
- รูปที่บันทึกจะไม่มีข้อมูล EXIF เดิม

## Build APK
Push ขึ้น GitHub แล้ว workflow `.github/workflows/android.yml` จะสร้าง `app-debug.apk` ให้ดาวน์โหลดที่แท็บ Actions → Artifacts
หรือรันในเครื่อง: `./gradlew assembleDebug`

## แก้ไขวิดีโอ (v2.1)
- ปุ่ม Edit ในหน้าดูวิดีโอ: ตัดช่วง (Trim) และปรับ Brightness / Contrast / Saturation / Warmth
- บันทึกเป็นวิดีโอใหม่ใน Movies/Photo (Android 10+) ด้วย Media3 Transformer

## v2.2
- Video editor: Trim, Crop, Rotate, Filter, Adjust
- UI language is English by default
- Smoother animations (shared easing, spring press feedback, animated tab/panel changes)
- Watermark: opacity slider replaces the size slider (pinch on the photo still resizes)
- v2.3: new icon set (outline 1.9, squircle tiles), orange accent

## Preview

`preview/index.html` is an interactive browser mockup of this version. Open it in any browser to check the design before building the APK.

## Updating without losing data

Builds are signed with the fixed key in `app/debug.keystore`, and the package name stays `com.example.photo`. Install a newer APK directly over the old one (versionCode must go up each time) and tags, filters and watermark templates are kept. If the installed app came from an older build signed with a different key, uninstall it once; later updates then install over it.

## Release
- Push to main: builds `Photo.apk` (kept in Actions -> run -> Artifacts). Signed with the real key if the secrets exist, otherwise with the old debug key.
- Create a Release with tag `v1.0.2` (or push the tag): builds, signs with the real key and attaches `Photo.apk` to the Release.
- Version comes from the tag (`v1.0.2` -> 1.0.2); versionCode = 100 + run number, so no file needs editing.
- Secrets (Settings -> Secrets and variables -> Actions): `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
- Never commit the .jks and keep a backup: losing it means users can't update over the old install.

## Tag backup (v1.0.1)
⋯ menu → **Export tags** saves `photo-tags.json` (each tag with its photos: file name, date, album, size).
**Import tags** merges a file back in (matches by photo key, then by file name + size). Nothing is removed on import.

## Update by uploading a zip
Upload the project `.zip` to the repo root (Add file -> Upload files, commit to main). The workflow `Apply update zip`
unpacks it over the repo (deleting removed files), removes the zip and starts the build. `.github/` files are not changed by it.
