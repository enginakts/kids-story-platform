package com.kidstory.backend.controller;

import com.kidstory.backend.dto.StoryDetailResponse;
import com.kidstory.backend.dto.StoryOptionsResponse;
import com.kidstory.backend.dto.StoryReportRequest;
import com.kidstory.backend.dto.StoryRequest;
import com.kidstory.backend.dto.StoryShareRequest;
import com.kidstory.backend.dto.StorySummaryResponse;
import com.kidstory.backend.dto.StoryTitleRequest;
import com.kidstory.backend.service.StoryAudioService;
import com.kidstory.backend.service.StoryImageService;
import com.kidstory.backend.service.StoryReportService;
import com.kidstory.backend.service.StoryService;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.annotation.DeleteMapping;

/** Mobil API. POST 202 döner: masal arka planda hazırlanır, durum GET ile izlenir. */
@ApiController
@RequestMapping("/api/v1/stories")
@RequiredArgsConstructor
public class StoryController {

    private final StoryService service;
    private final StoryAudioService audio;
    private final StoryImageService images;
    private final StoryReportService reports;

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    StorySummaryResponse create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody StoryRequest request) {
        return service.request(parentId(jwt), request);
    }

    /**
     * Kaydedilmiş masallar, 20'şer (page 0'dan başlar; 20'den az gelirse son sayfadır). childId verilirse yalnızca o çocuğunkiler,
     * favorites=true ise yalnızca favoriler.
     */
    @GetMapping
    List<StorySummaryResponse> list(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) Long childId,
                                    @RequestParam(defaultValue = "false") boolean favorites, @RequestParam(defaultValue = "0") int page) {
        return service.list(parentId(jwt), childId, favorites, page, StoryService.PAGE_SIZE);
    }

    @GetMapping("/counts")
    StoryService.Counts counts(@AuthenticationPrincipal Jwt jwt) {
        return service.counts(parentId(jwt));
    }

    /** Masalı dosyalarıyla kalıcı olarak siler; kredi iade edilmez. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        service.delete(parentId(jwt), id);
    }

    /** "Son üretilen": kaydedilmemiş, süresi dolmamış en yeni masal (liste yalnızca kaydedilenleri döner). Yoksa 204. */
    @GetMapping("/latest")
    ResponseEntity<StorySummaryResponse> latest(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) Long childId) {
        return service.latestUnsaved(parentId(jwt), childId).map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/options")
    StoryOptionsResponse options() {
        return StoryOptionsResponse.create();
    }

    @GetMapping("/{id}")
    StoryDetailResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return service.get(parentId(jwt), id);
    }

    /** Geçici masalı kaydeder; başlık isteğe bağlıdır (gövde boş olabilir). */
    @PostMapping("/{id}/save")
    StorySummaryResponse save(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                              @RequestBody(required = false) StoryTitleRequest request) {
        return service.save(parentId(jwt), id, request == null ? null : request.title());
    }

    /** "Kaydetme": geçici masalı dosyalarıyla siler. Kaydedilmiş masalda 409. */
    @PostMapping("/{id}/discard")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void discard(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        service.discard(parentId(jwt), id);
    }

    @PutMapping("/{id}/title")
    StorySummaryResponse rename(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @RequestBody StoryTitleRequest request) {
        service.rename(parentId(jwt), id, request.title());
        return service.get(parentId(jwt), id).story();
    }

    /** Favorilere ekle (yalnızca kaydedilmiş masal). */
    @PutMapping("/{id}/favorite")
    StorySummaryResponse favorite(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return service.favorite(parentId(jwt), id, true);
    }

    @DeleteMapping("/{id}/favorite")
    StorySummaryResponse unfavorite(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return service.favorite(parentId(jwt), id, false);
    }

    /** Reels'te paylaşma isteği (yönetici onayından sonra yayına girer). */
    @PostMapping("/{id}/share")
    StorySummaryResponse share(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                               @RequestBody(required = false) StoryShareRequest request) {
        return service.share(parentId(jwt), id, request != null && request.showRealName());
    }

    @DeleteMapping("/{id}/share")
    StorySummaryResponse unshare(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return service.unshare(parentId(jwt), id);
    }

    /** Ebeveyn masalı uygunsuz bulduğunu bildirir; masal yönetici incelemesine düşer. */
    @PostMapping("/{id}/report")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void report(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @RequestBody StoryReportRequest request) {
        reports.report(parentId(jwt), id, request.reason(), request.note());
    }

    /** Sahne sesi (MP3). Range istekleri desteklenir; yalnızca masalın sahibi indirebilir. */
    @GetMapping("/{id}/scenes/{number}/audio")
    ResponseEntity<Resource> sceneAudio(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @PathVariable int number) {
        return audioResponse(audio.file(parentId(jwt), id, number));
    }

    /** Hazırlanamamış sahne seslerini yeniden kuyruğa koyar. 202 döner; durum GET /{id} ile izlenir. */
    @PostMapping("/{id}/audio")
    @ResponseStatus(HttpStatus.ACCEPTED)
    StoryDetailResponse.Progress requestAudio(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        audio.requestAudio(parentId(jwt), id);
        return service.get(parentId(jwt), id).audio();
    }

    /** Sahne resmi. Yalnızca masalın sahibi indirebilir. Kapak, 1. sahnenin resmidir. */
    @GetMapping("/{id}/scenes/{number}/image")
    ResponseEntity<Resource> sceneImage(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @PathVariable int number) {
        StoryImageService.ImageFile file = images.file(parentId(jwt), id, number);
        return media(file.resource(), file.mimeType());
    }

    /** Hazırlanamamış sahne resimlerini yeniden kuyruğa koyar. */
    @PostMapping("/{id}/images")
    @ResponseStatus(HttpStatus.ACCEPTED)
    StoryDetailResponse.Progress requestImages(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        images.requestImages(parentId(jwt), id);
        return service.get(parentId(jwt), id).images();
    }

    static ResponseEntity<Resource> media(Resource resource, String mimeType) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(mimeType))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePrivate())
                .body(resource);
    }

    static ResponseEntity<Resource> audioResponse(StoryAudioService.AudioFile file) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.mimeType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePrivate())
                .body(file.resource());
    }

    private Long parentId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
