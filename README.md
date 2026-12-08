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
