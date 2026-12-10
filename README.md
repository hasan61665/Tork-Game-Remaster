# Tork Game Remaster — v0.2 deneysel
GameTork Studios. Türkçe dikey Android uygulaması. APK için Actions veya Releases.
## İşlevler
* APK, ZIP biçimli OBB/DATA ve ZIP içindeki oyun arşivleri; XAPK/APKS arşivlerinde split paketler raporlanır, değişiklik yapılmaz.
* PNG/JPEG/WebP doku yükseltme, oran ve alfa korunur; 2x işlem, seçilen boyut tavanı, bellek sınırı. ONNX Runtime ile kullanıcı tarafından seçilen uyumlu RGB NCHW süper çözünürlük modeli; model dahil değildir. Klasik ölçekleme ayrı seçenektir.
* ML Kit ile uygun JSON yerelleştirme dosyalarını Türkçeleştirme; ilk model indirmesi internet gerektirir. Anahtarlar ve yer tutucular korunur, kod benzeri değerler atlanır.
* APK motor, SDK, ABI analizi; açıkça seçildiğinde mevcut sayısal targetSdkVersion 24 altındaysa 24'e yükseltme denemesi. Bu, gerçek Android 15 uyumluluğu garantisi değildir.
* APK yeniden paketleme, ayrı yerel imza, apksig doğrulama; çıktı kaydetme ve Android kurulum ekranı.
* Orijinal dosyalara dokunulmaz. OBB/DATA doğrudan sistem klasörlerine yazılmaz.
## Sınırlar
Unity serialized assets, RenderWare TXD, Unreal, şifreli özel formatlar, split APK yeniden paketleme, 32->64 bit, ELF 16 KB yeniden derleme, kaynak kodu olmayan motor değişiklikleri henüz desteklenmez. RemasterBlaster doğrudan entegre değildir. Doku yükseltme 3D geometriyi değiştirmez. 8K seçim bir tavan, her doku 8K olmaz; bellek koruması uygulanır. Arka plan ve cihaz testleri henüz yoktur. Sadece değiştirme yetkiniz bulunan oyunlarda kullanın. İmza değişikliği orijinal oyunun üzerine kurulumu engelleyebilir; kayıtları yedekleyin.
## Kaynak bağımlılıklar
- https://github.com/microsoft/onnxruntime (MIT)
- https://android.googlesource.com/platform/tools/apksig/ (Apache 2.0)
- https://developers.google.com/ml-kit/language/translation/android (Google SDK koşulları)
- https://github.com/xinntao/Real-ESRGAN (uyumlu ONNX dışarıdan seçilebilir; dahil değil)

## v0.3
- WebView/HTML5 paketlerinde mevcut index.html ve kaynakları ZIP olarak çıkarma. Unity/GTA/Java/native kod HTML5'e otomatik dönüşmez. Tarayıcı uyumu garanti edilmez.
- XAPK/APKS içindeki APK'lar aynı anahtar ile yeniden imzalanır; OBB de işlenebilir. Çıktı genel split ZIP, orijinal toc.pb/XAPK metadatası oluşturulmaz. Cihaz varyantı seçimi ve yükleme ayrı işlem.
- CI derlemesinde SHA256 ile doğrulanan Real-ESRGAN x2 ONNX (SceneWorks/real-esrgan-onnx, BSD-3-Clause) dahil edilir; CPU çalıştırma ağır olabilir. Model kullanıcı tarafından kapatılabilir.
- Unity/RenderWare özel biçimleri, kaynak kodu olmadan ARM32->ARM64 ve fiziksel telefon testi tamamlanmamıştır.

## v0.4 Unity araçları
Android uygulamasında Araçlar > Unity Proje Araçları: APK/OBB/DATA kurtarma iş paketi, kaynak ZIP ile WebGL ve Android derleme iş paketi. Dosyalar otomatik yüklenmez. Projeyi veya iş paketini sadece yetkili olduğunuz özel bir depoya ekleyin; bu depo herkese açıktır. Unity iş akışını kendi özel kopyanızda kullanın. Actions > Unity recovery and game build > Run workflow, job_archive olarak depoya göre ZIP yolu verin. recover modu AssetRipper'ı resmi GitHub release üzerinden izole runner'da indirir, kurtarılan projeyi artifact olarak verir. Sonucu Unity'de kontrol edin ve düzeltin. WebGL ve Android modları orijinal/kontrol edilmiş Unity kaynak projesi ve geçerli Unity lisansı (UNITY_LICENSE veya uygun seri/hesap bilgileri) gerektirir. Android hedef API 35 ve ARM64 IL2CPP kaynak derleme denemesidir; eski yerel kütüphaneleri dönüştürmez. Unity sürümü uyumlu olmalıdır. Cpp2IL ve ILSpy bağımsız araçlar olarak manuel kullanılabilir; otomatik kod onarımı henüz yoktur. Unity oyun kaynakları ve lisans olmadan uçtan uca test yapılmamıştır.
Kaynaklar: https://github.com/AssetRipper/AssetRipper (GPL-3.0, ayrı araç); https://github.com/game-ci/unity-builder (MIT); https://github.com/SamboyCoding/Cpp2IL ; https://github.com/icsharpcode/ILSpy .

## v0.5 — OBB / Unreal Engine tools
Android: Araçlar > OBB / Unreal Engine. OBB/ZIP file signatures, nested archives up to 8 GiB per archive subject to free disk, Unreal cooked package and TFC detection, report ZIP. Standalone DDS DXT1/DXT5 top mip can be decoded to PNG and optionally enhanced with the bundled ONNX model. Exported images are not written back to the game. UE3 cooked/TFC rewriting is NOT implemented. No ARM32->ARM64 binary translation. Godfire cache has not been tested.
Desktop, with official UE Viewer installed: `python3 tools/ue3_export.py --umodel /path/to/umodel --output exported game.obb cache.zip`. Runs locally and records each package's export logs. The UE Viewer executable is not bundled (upstream does not declare a redistribution license on its project page). Compatibility with Godfire is unverified. Import exported PNGs in a ZIP for AI enhancement; there is no automatic UE3 texture reinsertion. Original files remain untouched. See https://www.gildor.org/en/projects/umodel and https://github.com/gildor2/UEViewer .

## v0.6 — project separation, split installer, Unity textures
New game selection starts a new active project. Previous output files are preserved on a separate history page. Outputs for the current operation appear separately, and signed split ZIPs now have an install action using Android PackageInstaller sessions with user confirmation and result callback. Only one base APK and compatible split set of the same package/version are accepted; OBB-containing archives and multi-variant packages may require separate handling. Installation still depends on signature, ABI, Android restrictions and original package integrity.
Experimental on-device Unity Texture2D writer supports standalone serialized assets versions 17–22, known Unity 5.5/2017–2021 Android layouts, RGB24, RGBA32, ARGB32 and ETC1; validated inline data and matching resource sidecars in the same ZIP, mipmap chains, original format preserved. No support for encrypted assets, ASTC/ETC2, Crunch, sprite atlas resizing or UnityFS bundle rewriting. Skips unsupported/ambiguous textures. Source data capped at 64 MiB and output at 96 MiB per serialized file. Reference formats: https://github.com/K0lb3/UnityPy and https://github.com/Perfare/AssetStudio . West Gunfighter package and physical Android install not tested.

## v0.7 — Unity 2022
Native editor recognizes 32-hex-character assets/bin/Data paths and Unity 2022.3 mipmap limit group layout. Experimental 16-bit ARGB4444/RGBA4444 decode and encode, ETC1 and existing formats. Independent header analysis of West Gunfighter found 110 inline texture candidates under the default bounds, not a successful texture render or installation test. Split serialized asset files and ETC2/ASTC remain unsupported by the native writer. IL2CPP v31: only 11 explicitly reviewed English literal strings are matched and replaced, not arbitrary game text. Appending relocated literal bytes is experimental; font coverage and runtime have not been verified.
Local UnityPy bridge (not embedded in APK): install UnityPy and Pillow in a compatible Python environment; `python tools/unitypy_bridge.py /path/to/asset catalog` extracts Texture2D and TextAsset; add reviewed files named <id>.replacement.png or <id>.replacement.txt; `python tools/unitypy_bridge.py /path/to/asset catalog --apply /path/to/new.asset` attempts to save and reopen. Same texture dimensions and format required. No automatic publication of user game files. UnityPy bridge integration has not been executed in this environment because UnityPy is unavailable. No full APK-to-HTML conversion; use the existing experimental recovery and licensed Unity WebGL workflow. Sources: https://github.com/K0lb3/UnityPy ; https://github.com/elfilibusterismo/UABE-Android .

## v0.7.2 — Background processing
Remaster, OBB scan/export, Unity job preparation and HTML extraction run in a foreground dataSync service, with a partial wake lock while active (maximum 6 hours). Android 13+ notification permission is requested. Notifications display current stage, actual stage counts when known, elapsed time and cancellation, then a completion/error notification. The activity reconnects to the same service after reopening. Source files remain untouched; results are staged separately before publishing. Android 15 imposes a shared 6-hour background service budget; forced stop, process death or vendor battery restrictions can interrupt work. Interrupted jobs cannot resume from a checkpoint yet. File picker import, manual external file export, and Android installation are not migrated to the foreground service. No physical-device runtime test has been performed.

## v0.8.0 — motor araçları
- Motor raporu: HTML5, Unity, Godot, Unreal, Android, C/C++ ve Java/Kotlin kaynak işaretleri. Eksik veya şifreli kaynaklar teşhis edilemeyebilir.
- Araçlar > Oyun Motorları: Godot APK/PCK kurtarma paketi (GDRETools), Godot kaynak ZIP Web derleme paketi. İş akışı: Actions > Godot recovery and HTML5 build. Yetkili özel depoda çalıştırın; APK/oyun kaynakları otomatik yüklenmez. Kurtarma için resmi GDRE release tag seçin. Kaynak Web derlemesi için projenin uyumlu Godot 4.3+ sürümü, GDScript ve Compatibility renderer gerekir. Çıktı HTML/JS/WASM/PCK kontrolünden geçer; tam oynanış doğrulaması değildir.
- Unity kurtarma ve kaynak WebGL akışı korunur. Unreal UE Viewer kaynak çıkarımıdır. C/C++ ve Java/Kotlin motorları için kaynak portu gerekir; otomatik APK→HTML5 dönüşümü yoktur.
- Orijinal hassas dokular korunur; Türkçeleştirme CSV/JSON ve Unity metin tablolarını kapsar; tüm metinler veya fiziksel cihaz testleri garanti edilmez.

### C/C++ ve libGDX web kaynak derleme
Actions > C++ and libGDX source HTML5 build. Sadece yetkili, incelenmiş kaynak ZIP'i özel depoda kullanın. Emscripten uyumlu CMake projesi veya HTML/GWT modülü olan libGDX projesi gerekir. CMake çıktısı index.html üretmelidir; libGDX için web_output çoğunlukla dist. APK, DEX ve SO dosyaları kaynak proje yerine geçmez. Yerel HTML varlık referansları kontrol edilir; tarayıcıda oynanış testi değildir.

## v0.8.1 — Unreal HTML5 ve APK kurtarma
- Unreal kaynak proje paketi ve Windows self-hosted runner iş akışı. Yalnız özel depoda, incelenmiş kaynaklarla, geçerli Epic erişimi/lisansı ve önceden derlenmiş UE4.24/4.27 HTML5 platform uzantısı olan izole derleme bilgisayarında çalışır. Runner etiketi: unreal-html5. Ortam değişkeni UE_HTML5_ROOT motor kökünü göstermelidir. Kurulum: https://github.com/SpeculativeCoder/UnrealEngine-HTML5-ES3. Bu motor APK içine dahil edilmez. UE3/UE5 veya cooked APK otomatik kaynak porta dönüşmez.
- JADX v1.5.3 ile APK/APKS/XAPK kaynak kurtarma; DEX kodu ve kaynaklar çıktıya alınır, native SO envanteri raporlanır. APK çalıştırılmaz. Eksik decompilation veya native kod nedeniyle orijinal proje garantisi yok. Çıktı HTML5 değildir.
- GitHub'a oyun dosyaları otomatik yüklenmez. Yalnız değiştirme/işleme yetkisi bulunan dosyaları özel depoda kullanın. Unreal/JADX motor akışları gerçek oyun üzerinde doğrulanmamıştır.

## v0.9.0 — Unity AutoWebGL
Araçlar > Unity Proje Araçları > Unity HTML5 iş paketi. Özel deponuzda Actions > Unity recovery and game build > AutoWebGL, job_archive yolunu ve trusted_source seçimini verin. Geçerli Unity lisansı gerekir. Kaynak varsa doğrudan, yoksa AssetRipper kurtarma sonrası deneysel WebGL derlemesi denenir. Eksik script referansları hata verir; tarayıcı açılışı ve ilk sahne/frame test edilir. Başlangıç testi tam oyun veya mobil test değildir. Çıktıyı HTTP sunucusuyla açın; file:// desteklenmez. Sıkıştırma kapatılır, dosya boyutu büyüyebilir. Android SDK, native eklentiler ve kayıp kodlar manuel port gerektirir. Gerçek oyun üzerinde doğrulanmadı.
