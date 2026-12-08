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
