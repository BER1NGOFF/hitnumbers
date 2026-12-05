# Hit Numbers (Minecraft 1.21.11, Fabric)

Boshqa mavjudot (zombie, bot, o'yinchi) zarba yesa, tepasida zarar raqami uchib chiqadi.
Faqat klient tomonda ishlaydi (serverga mod kerak emas).

- Yoqish/o'chirish tugmasi: **K** (Controls > Key Binds > Hit Numbers dan o'zgartirsa bo'ladi)
- Holat saqlanadi: config/hitnumbers.properties
- Rang: oq = oddiy zarba, qizil = 6+ zarar, oltin katta = 15+ zarar (mace smash)
- Sozlamalar (o'lcham, davomiylik, rang chegarasi): src/main/java/com/hitnumbers/HitNumbersClient.java ning tepasida

## Yig'ish (build)

### 1-usul: kompyuterda
1. JDK 21 o'rnat (Temurin 21).
2. Shu papkada terminal och:
   - Windows: `gradlew.bat build`
   - Linux/Mac: `./gradlew build`
3. Tayyor fayl: `build/libs/hitnumbers-1.0.0.jar` (`-sources` yozuvli emas!)

### 2-usul: GitHub orqali (JDK shart emas)
1. github.com da bepul akkaunt och, yangi repository yarat.
2. Shu papkadagi hamma narsani (yashirin `.github` papkasi bilan) repository'ga yukla.
3. Actions bo'limida "build" tugagach, "Artifacts" ni yuklab ol -> ichidagi jar.

## O'rnatish
`.minecraft/mods` papkasiga 2 ta fayl tashla:
1. hitnumbers-1.0.0.jar
2. Fabric API (1.21.11 uchun, Modrinth'dan)
