// Masal hazırlanırken durum arka planda yoklanır (önce 4 sn, bir dakikadan sonra 8 sn arayla); hazır ya da başarısız olunca sayfa yenilenir.
(function () {
    var box = document.querySelector("[data-wait-url]"), started = Date.now();
    if (!box) return;
    function next() { setTimeout(poll, Date.now() - started > 60000 ? 8000 : 4000); }
    function poll() {
        fetch(box.dataset.waitUrl, { headers: { "Accept": "application/json" }, credentials: "same-origin" })
            .then(function (r) { if (!r.ok) throw new Error(r.status); return r.json(); })
            .then(function (d) { if (d.status === "PENDING" || d.status === "GENERATING") next(); else location.reload(); })
            .catch(next);
    }
    next();
})();
