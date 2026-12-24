// Silme gibi geri alınması zor işlemlerden önce onay ister (data-confirm).
document.addEventListener("submit", function (e) {
    var message = e.target.getAttribute("data-confirm");
    if (message && !window.confirm(message)) { e.preventDefault(); return; }
    // Çift tıklamada aynı form ikinci kez gönderilmesin (data-once)
    if (e.target.hasAttribute("data-once")) {
        if (e.target.dataset.sent) { e.preventDefault(); return; }
        e.target.dataset.sent = "1";
    }
});
// Geri tuşuyla dönülünce düğmeler yeniden açılır
window.addEventListener("pageshow", function () {
    document.querySelectorAll("form[data-once]").forEach(function (form) { delete form.dataset.sent; });
});
