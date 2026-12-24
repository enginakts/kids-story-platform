// Gizli başlangıç durumları yalnızca betik çalışıyorsa uygulanır; hareket betiği 3 sn içinde açılmazsa içerik görünür kalır.
document.documentElement.classList.add("js");
setTimeout(function () { if (!window.motionReady) document.documentElement.classList.remove("js"); }, 3000);
