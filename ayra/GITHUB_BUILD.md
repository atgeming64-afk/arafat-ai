# Arafat AI — GitHub diye APK banano (Android Studio lagbe na)

## Dhapo 1 — GitHub e repo kholo
1. github.com e jao → upore `+` → **New repository**
2. Repository name dao: `arafat-ai`
3. **Public** rakho (Private holeo hobe, kintu Public shohoj)
4. **Create repository** tap koro

## Dhapo 2 — File gulo upload koro
1. Notun repo page e **"uploading an existing file"** link e click koro
2. Amar deoa `ayra.zip` ta PC te unzip koro
3. Unzip kora folder er **vitorer shob file/folder** (`.github` folder soho) drag kore GitHub upload box e chere dao
   - ⚠️ Shudhu `ayra` folder ta upload korba na — or vitorer jinish gulo upload korba
   - `.github` folder ta lukano thakte pare — zip theke extract korle thakbe, thik moto drag koro
4. Niche **Commit changes** tap koro

## Dhapo 3 — APK banano
1. Repo te upore **Actions** tab e jao
2. **"Build Arafat AI APK"** run ta kholo — holud dot mane kaj cholche, sobuj tick mane hoye geche (2–5 minute lage)
3. Run khule niche **Artifacts** theke **Arafat-AI-debug-apk** download koro

## Dhapo 4 — Phone e install koro
1. Download kora zip ta phone e unzip koro → `app-debug.apk` paba
2. APK ta tap koro → **Install** → kholo
3. Prothombar **Install unknown apps** Allow korte hote pare — Allow kore dao

## Dhapo 5 — Key bosao (app active hobe)
1. App khule **Settings → API Keys** e jao
2. aistudio.google.com theke neoa Gemini key **Key 1** e paste koro → **Save → Test**
3. "ঠিক আছে" dekhale done — chaile Key 2-o bosate paro

## Jodi Actions e fail kore
- Actions run ta kholo → lal cross wala step ta kholo → error er screenshot amake pathao, ami thik kore dibo
- Shobcheye common karon: `.github` folder upload hoy nai, ba shudhu `ayra` folder ta upload kora hoyeche
