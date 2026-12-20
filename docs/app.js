(() => {
  const translations = {
    en: {
      navComparison: "Comparison",
      navPipeline: "Pipeline",
      navDownload: "Download",
      eyebrow: "SOURCE-AVAILABLE ANDROID CAMERA · v1.0.1",
      heroTitle: "Multi-frame optical clarity for Android.",
      heroLead:
        "Stack 4 to 256 frames on a tripod and reconstruct low-noise, high-detail photographs up to 600MP locally on your device using FP32 OpenGL ES 3.0 shaders and Catmull-Rom sampling.",
      downloadApk: "Download v1.0.1 APK",
      viewRelease: "Release Notes",
      specFramesLabel: "FRAMES",
      specResLabel: "TARGET RES",
      specEngineLabel: "SHADERS",
      specOsLabel: "PLATFORM",
      specPrivacyLabel: "PROCESSING",
      specPrivacyVal: "On-Device",
      compKicker: "REAL CAPTURE SAMPLE",
      compTitle: "Inspect the micro-texture difference",
      loupeOn: "Loupe: ON",
      loupeOff: "Loupe: OFF",
      capLeft: "LEFT: Shot with Pixel Shift",
      capHint: "Move or drag across the image to magnify",
      capRight: "RIGHT: Normal Photo",
      pipeKicker: "ARCHITECTURE & ENGINE",
      pipeTitle: "Built for clean, artifact-free stacking",
      f1Title: "FP32 GPU Pipeline",
      f1Desc:
        "OpenGL ES 3.0 vertex and fragment shaders run at full highp float precision with RGBA16F accumulation FBO (and RGBA8 fallback) to prevent coordinate quantization blocks at ultra-high resolution.",
      f2Title: "Bicubic Catmull-Rom & Gaussian Sharpening",
      f2Desc:
        "5-tap Catmull-Rom sampling eliminates bilinear grid seams, followed by an isotropic 9-tap Gaussian unsharp mask with luma-only detail extraction and smoothstep noise-floor coring.",
      f3Title: "Hybrid, GPU & CPU Engines",
      f3Desc:
        "Switch freely between GPU, multi-threaded CPU vertical-strip blending, and Hybrid mode—which automatically balances speed, detail, and available RAM across 12MP to 600MP presets.",
      f4Title: "Night Shift, HDR & Anti-Ghosting",
      f4Desc:
        "Reduce sensor noise in low light with Night Shift, blend bracketed exposures with Light Balance HDR fusion, and suppress moving objects against the reference frame with Anti-Ghosting.",
      f5Title: "Precision Camera Controls",
      f5Desc:
        "Includes a real-time StabilityMeter for tripod alignment, live F / ISO / SHUTTER / RES HUD, tap-to-focus with long-press AF/AE Lock, 3×3 grid overlay, and hardware shutter support.",
      f6Title: "Adaptive Layout & Local Privacy",
      f6Desc:
        "Designed for portrait phones and landscape tablets with a built-in Album. Every frame is processed strictly on-device and saved directly to Pictures/PixelShift with zero cloud uploads.",
      dlKicker: "RELEASE v1.0.1",
      dlTitle: "Install on Android",
      dlDesc:
        "Signed release APK ready for Android 8.0 and newer. For sharpest multi-frame alignment, place your phone on a tripod and watch the StabilityMeter turn green.",
      browseSource: "Browse Source",
      dlNote:
        "Upgrading from v1.0.0? Uninstall v1.0.0 first before installing v1.0.1 due to the updated release signing key.",
      faqTitle: "Frequently Asked Questions",
      q1: "How does Pixel Shift improve photo detail?",
      a1: "It captures between 4 and 256 consecutive frames and averages them in a high-precision accumulation buffer. Random sensor noise cancels out while real fine texture is preserved cleanly without synthetic grid artifacts.",
      q2: "Are my photos uploaded to any server?",
      a2: "No. All multi-frame stacking, HDR fusion, and sharpening happen locally on your Android device. Output files are saved only to your Pictures/PixelShift folder.",
      q3: "What Android version and hardware are recommended?",
      a3: "Pixel Shift supports Android 8.0+ (API 26) and works best on devices supporting OpenGL ES 3.0 with a sturdy tripod. High-memory devices handle 200MP–600MP presets smoothly in Hybrid/CPU mode.",
      q4: "Is Pixel Shift free to use? Can I copy or reuse the code?",
      a4: "The official APK is free for personal, non-commercial use, and the source code is publicly viewable for transparency. However, all rights are reserved: copying, modifying, using the code in other projects, redistributing, or any commercial use is strictly prohibited without written permission.",
      footerReleases: "Releases"
    },
    tr: {
      navComparison: "Karşılaştırma",
      navPipeline: "Mimari",
      navDownload: "İndir",
      eyebrow: "KAYNAK KODU GÖRÜNTÜLENEBİLİR · TÜM HAKLARI SAKLI · v1.0.1",
      heroTitle: "Android için çok kareli optik netlik.",
      heroLead:
        "Tripod üzerinde 4 ila 256 kare yakalayın; FP32 OpenGL ES 3.0 shader'ları ve Catmull-Rom örneklemesi ile tamamen cihazınızda 600MP'e kadar düşük gürültülü, yüksek detaylı fotoğraflar oluşturun.",
      downloadApk: "v1.0.1 APK İndir",
      viewRelease: "Sürüm Notları",
      specFramesLabel: "KARE SAYISI",
      specResLabel: "HEDEF ÇÖZÜNÜRLÜK",
      specEngineLabel: "SHADER",
      specOsLabel: "PLATFORM",
      specPrivacyLabel: "İŞLEME",
      specPrivacyVal: "Cihazda Yerel",
      compKicker: "GERÇEK ÇEKİM ÖRNEĞİ",
      compTitle: "Mikro doku farkını yakından inceleyin",
      loupeOn: "Büyüteç: AÇIK",
      loupeOff: "Büyüteç: KAPALI",
      capLeft: "SOL: Pixel Shift ile Çekildi",
      capHint: "Yakınlaştırmak için görsel üzerinde gezdirin veya sürükleyin",
      capRight: "SAĞ: Normal Fotoğraf",
      pipeKicker: "MİMARİ VE İŞLEME MOTORU",
      pipeTitle: "Desen ve iz oluşturmayan temiz istifleme",
      f1Title: "FP32 GPU Hattı",
      f1Desc:
        "OpenGL ES 3.0 vertex ve fragment shader'ları tam highp float hassasiyetinde RGBA16F biriktirme FBO'su (RGBA8 yedekli) ile çalışarak yüksek çözünürlükte bloklanma izlerini önler.",
      f2Title: "Bikübik Catmull-Rom ve Gaussian Keskinleştirme",
      f2Desc:
        "5 noktalı Catmull-Rom örneklemesi bilinear ızgara geçişlerini kaldırır; ardından yalnızca parlaklık (luma) odaklı izotropik 9 noktalı Gaussian unsharp mask ve gürültü tabanı koruması uygulanır.",
      f3Title: "Hibrit, GPU ve CPU Motorları",
      f3Desc:
        "GPU, çok iş parçacıklı CPU dikey şerit birleştirme ve 12MP–600MP arası hız, detay ve RAM kullanımını otomatik dengeleyen Hibrit mod arasında özgürce geçiş yapın.",
      f4Title: "Night Shift, HDR ve Anti-Ghosting",
      f4Desc:
        "Night Shift ile düşük ışık gürültüsünü azaltın, Light Balance HDR birleştirme ile farklı pozlamaları harmanlayın ve Anti-Ghosting ile hareketli nesne izlerini bastırın.",
      f5Title: "Hassas Kamera Kontrolleri",
      f5Desc:
        "Tripod hizalaması için canlı StabilityMeter, F / ISO / SHUTTER / RES göstergesi, dokunarak odaklama ve uzun basarak AF/AE Kilidi, 3×3 ızgara ve donanım deklanşörü desteği sunar.",
      f6Title: "Uyarlanabilir Arayüz ve Gizlilik",
      f6Desc:
        "Dikey telefon ve yatay tablet ekranlarına uyum sağlar, yerleşik Albüm içerir. Tüm kareler yalnızca cihazda işlenir ve buluta yüklenmeden Pictures/PixelShift klasörüne kaydedilir.",
      dlKicker: "SÜRÜM v1.0.1",
      dlTitle: "Android'e Yükleyin",
      dlDesc:
        "Android 8.0 ve üzeri için imzalı release APK hazır. En keskin sonuç için telefonunuzu tripoda sabitleyip StabilityMeter'ın yeşile dönmesini bekleyin.",
      browseSource: "Kaynak Kodu",
      dlNote:
        "v1.0.0'dan yükseltiyorsanız, güncellenen release imza anahtarı nedeniyle v1.0.1'i kurmadan önce v1.0.0'ı kaldırın.",
      faqTitle: "Sıkça Sorulan Sorular",
      q1: "Pixel Shift fotoğraf detayını nasıl artırır?",
      a1: "Ardışık 4 ila 256 kare yakalayıp yüksek hassasiyetli bir biriktirme belleğinde ortalar. Rastgele sensör gürültüsü azalırken gerçek ince dokular yapay desen izi olmadan korunur.",
      q2: "Fotoğraflarım herhangi bir sunucuya yükleniyor mu?",
      a2: "Hayır. Tüm çok kareli istifleme, HDR birleştirme ve keskinleştirme işlemleri tamamen Android cihazınızda yerel olarak yapılır. Çıktılar yalnızca Pictures/PixelShift klasörüne kaydedilir.",
      q3: "Hangi Android sürümü ve donanım önerilir?",
      a3: "Android 8.0+ (API 26) desteklenir; en iyi sonuç OpenGL ES 3.0 destekli cihazlarda ve sabit bir tripod ile alınır. Yüksek RAM'li cihazlar 200MP–600MP modlarını Hibrit/CPU motoruyla rahatça işler.",
      q4: "Pixel Shift ücretsiz mi? Kodları kopyalanabilir veya başka projelerde kullanılabilir mi?",
      a4: "Resmi APK kişisel ve ticari olmayan kullanım için ücretsizdir ve kaynak kodu şeffaflık amacıyla görüntülenebilir. Ancak tüm hakları saklıdır: kodun kopyalanması, değiştirilmesi, başka projelerde kullanılması, yeniden dağıtılması veya ticari amaçla kullanılması yazılı izin olmadan kesinlikle yasaktır.",
      footerReleases: "Sürümler"
    }
  };

  let currentLang = "en";
  let loupeEnabled = true;
  let zoomLevel = 2;

  const langToggle = document.getElementById("lang-toggle");
  const loupeToggle = document.getElementById("loupe-toggle");
  const zoomButtons = Array.from(document.querySelectorAll("[data-zoom]"));
  const stage = document.getElementById("loupe-stage");
  const img = document.getElementById("comparison-img");
  const lens = document.getElementById("loupe-lens");

  function applyLanguage(lang) {
    currentLang = lang;
    const dict = translations[lang];
    document.documentElement.lang = lang;
    document.querySelectorAll("[data-i18n]").forEach((el) => {
      const key = el.getAttribute("data-i18n");
      if (key && dict[key]) {
        el.textContent = dict[key];
      }
    });
    if (langToggle) {
      langToggle.textContent = lang === "en" ? "TR" : "EN";
    }
    if (loupeToggle) {
      loupeToggle.textContent = loupeEnabled ? dict.loupeOn : dict.loupeOff;
    }
  }

  function updateLens(clientX, clientY) {
    if (!loupeEnabled || !stage || !img || !lens) return;
    const rect = img.getBoundingClientRect();
    if (rect.width === 0 || rect.height === 0) return;

    const x = Math.max(0, Math.min(rect.width, clientX - rect.left));
    const y = Math.max(0, Math.min(rect.height, clientY - rect.top));
    const lensRadius = lens.offsetWidth / 2;

    lens.style.left = `${x}px`;
    lens.style.top = `${y}px`;
    lens.style.backgroundImage = `url("${img.currentSrc || img.src}")`;
    lens.style.backgroundSize = `${rect.width * zoomLevel}px ${rect.height * zoomLevel}px`;
    lens.style.backgroundPosition = `${-(x * zoomLevel - lensRadius)}px ${-(y * zoomLevel - lensRadius)}px`;
    lens.classList.add("is-visible");
  }

  function hideLens() {
    if (lens) {
      lens.classList.remove("is-visible");
    }
  }

  if (langToggle) {
    langToggle.addEventListener("click", () => {
      applyLanguage(currentLang === "en" ? "tr" : "en");
    });
  }

  if (loupeToggle) {
    loupeToggle.addEventListener("click", () => {
      loupeEnabled = !loupeEnabled;
      loupeToggle.classList.toggle("is-active", loupeEnabled);
      loupeToggle.setAttribute("aria-pressed", String(loupeEnabled));
      loupeToggle.textContent = loupeEnabled
        ? translations[currentLang].loupeOn
        : translations[currentLang].loupeOff;
      if (!loupeEnabled) hideLens();
    });
  }

  zoomButtons.forEach((btn) => {
    btn.addEventListener("click", () => {
      zoomLevel = Number(btn.getAttribute("data-zoom")) || 2;
      zoomButtons.forEach((b) => b.classList.toggle("is-active", b === btn));
    });
  });

  if (stage) {
    stage.addEventListener("pointermove", (e) => {
      if (e.pointerType === "mouse" || e.buttons > 0) {
        updateLens(e.clientX, e.clientY);
      }
    });
    stage.addEventListener("pointerdown", (e) => {
      updateLens(e.clientX, e.clientY);
    });
    stage.addEventListener("pointerleave", hideLens);
    stage.addEventListener("pointercancel", hideLens);
  }
})();
