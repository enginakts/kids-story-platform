package com.kidstory.backend.service;

import com.kidstory.backend.dto.ChildProfileResponse;
import com.kidstory.backend.dto.CreateChildRequest;
import com.kidstory.backend.entity.ChildProfile;
import com.kidstory.backend.entity.Parent;
import com.kidstory.backend.entity.StoryEnums;
import com.kidstory.backend.exception.ConflictException;
import com.kidstory.backend.exception.FieldValidationException;
import com.kidstory.backend.exception.NotFoundException;
import com.kidstory.backend.exception.PlanLimitException;
import com.kidstory.backend.repository.ChildProfileRepository;
import com.kidstory.backend.repository.ParentRepository;
import com.kidstory.backend.repository.StoryRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** parentId her zaman oturumdan veya token'dan gelir, istekten alınmaz. */
@Service
@RequiredArgsConstructor
public class ChildProfileService {

    private final ChildProfileRepository children;
    private final ParentRepository parents;
    private final InterestGuard interests;
    private final StoryRepository stories;
    private final BillingService billing;

    @Transactional(readOnly = true)
    public List<ChildProfileResponse> list(Long parentId) {
        return children.findByParentIdAndActiveTrueOrderByCreatedAtAsc(parentId).stream()
                .map(ChildProfileResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public ChildProfileResponse get(Long parentId, Long childId) {
        return ChildProfileResponse.from(owned(parentId, childId));
    }

    @Transactional
    public ChildProfileResponse create(Long parentId, CreateChildRequest request) {
        Parent parent = parents.lock(parentId).orElseThrow();
        int limit = billing.childLimit(parentId);
        if (children.countByParentIdAndActiveTrue(parentId) >= limit) {
            throw new PlanLimitException("PLAN_LIMIT", "Planınızda en çok " + limit
                    + " çocuk profili olabilir. Daha fazlası için bir kredi paketi seçebilirsiniz.");
        }
        ChildProfile child = new ChildProfile();
        child.setParent(parent);
        apply(child, request);
        return ChildProfileResponse.from(children.save(child));
    }

    @Transactional
    public ChildProfileResponse update(Long parentId, Long childId, CreateChildRequest request) {
        ChildProfile child = owned(parentId, childId);
        apply(child, request);
        return ChildProfileResponse.from(child);
    }

    /** Plan sınırına ulaşıldı: yeni profil için paket gerekir. */
    @Transactional(readOnly = true)
    public boolean limitReached(Long parentId) {
        return children.countByParentIdAndActiveTrue(parentId) >= billing.childLimit(parentId);
    }

    /** Profil ve bilgileri (yaş, ilgi alanları...) kalıcı olarak silinir; kaydedilmiş masallar ebeveynin kütüphanesinde kalır. */
    @Transactional
    public void remove(Long parentId, Long childId) {
        ChildProfile child = owned(parentId, childId);
        if (stories.existsByChildIdAndStatusIn(childId, List.of(StoryEnums.Status.PENDING, StoryEnums.Status.GENERATING))) {
            throw new ConflictException("Bu çocuk için bir masal hazırlanıyor. Masal hazır olunca profili kaldırabilirsiniz.");
        }
        children.delete(child);
    }

    private ChildProfile owned(Long parentId, Long childId) {
        return children.findByIdAndParentIdAndActiveTrue(childId, parentId)
                .orElseThrow(() -> new NotFoundException("Çocuk profili bulunamadı"));
    }

    private String interest(String field, String text, String childName) {
        interests.problem(text, childName).ifPresent(message -> {
            throw new FieldValidationException(field, message);
        });
        return InterestGuard.clean(text);
    }

    private void apply(ChildProfile child, CreateChildRequest r) {
        child.setName(r.name().trim());
        child.setAge(r.age());
        child.setGender(r.gender());
        child.setFavoriteAnimals(interest("favoriteAnimals", r.favoriteAnimals(), r.name()));
        child.setFavoriteColors(interest("favoriteColors", r.favoriteColors(), r.name()));
        child.setSpecialInterests(interest("specialInterests", r.specialInterests(), r.name()));
        if (r.bedtimeHour() != null) {
            child.setBedtimeHour(r.bedtimeHour());
        }
    }
}
