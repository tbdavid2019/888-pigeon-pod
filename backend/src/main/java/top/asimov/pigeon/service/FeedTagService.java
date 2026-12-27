package top.asimov.pigeon.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import top.asimov.pigeon.exception.BusinessException;
import top.asimov.pigeon.mapper.FeedTagMapper;
import top.asimov.pigeon.mapper.FeedTagMappingMapper;
import top.asimov.pigeon.model.entity.Feed;
import top.asimov.pigeon.model.entity.FeedTag;
import top.asimov.pigeon.model.entity.FeedTagMapping;
import top.asimov.pigeon.model.enums.FeedType;

@Service
public class FeedTagService {

  private static final Pattern SLUG_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9-_]{0,47}$");

  private final FeedTagMapper feedTagMapper;
  private final FeedTagMappingMapper feedTagMappingMapper;

  public FeedTagService(FeedTagMapper feedTagMapper, FeedTagMappingMapper feedTagMappingMapper) {
    this.feedTagMapper = feedTagMapper;
    this.feedTagMappingMapper = feedTagMappingMapper;
  }

  public List<FeedTag> listTags() {
    LambdaQueryWrapper<FeedTag> wrapper = new LambdaQueryWrapper<>();
    wrapper.orderByAsc(FeedTag::getCreatedAt).orderByAsc(FeedTag::getName);
    List<FeedTag> tags = feedTagMapper.selectList(wrapper);
    return tags != null ? tags : Collections.emptyList();
  }

  @Transactional
  public FeedTag createTag(FeedTag input) {
    FeedTag normalized = normalizeTag(input, null);
    normalized.setId("tag-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10));
    LocalDateTime now = LocalDateTime.now();
    normalized.setCreatedAt(now);
    normalized.setUpdatedAt(now);
    feedTagMapper.insert(normalized);
    return normalized;
  }

  @Transactional
  public FeedTag updateTag(String id, FeedTag input) {
    FeedTag existing = feedTagMapper.selectById(id);
    if (existing == null) {
      throw new BusinessException("Tag not found: " + id);
    }
    FeedTag updated = normalizeTag(input, existing);
    updated.setId(existing.getId());
    updated.setCreatedAt(existing.getCreatedAt() != null ? existing.getCreatedAt() : LocalDateTime.now());
    updated.setUpdatedAt(LocalDateTime.now());
    feedTagMapper.updateById(updated);
    return updated;
  }

  @Transactional
  public void deleteTag(String id) {
    FeedTag existing = feedTagMapper.selectById(id);
    if (existing == null) {
      throw new BusinessException("Tag not found: " + id);
    }
    feedTagMappingMapper.delete(
        new LambdaQueryWrapper<FeedTagMapping>().eq(FeedTagMapping::getTagId, id));
    feedTagMapper.deleteById(id);
  }

  public Map<String, List<FeedTag>> getTagsMapForFeeds(List<Feed> feeds) {
    if (feeds == null || feeds.isEmpty()) {
      return Collections.emptyMap();
    }
    List<FeedTag> allTags = listTags();
    if (allTags.isEmpty()) {
      return Collections.emptyMap();
    }
    Map<String, FeedTag> tagById = allTags.stream()
        .collect(Collectors.toMap(FeedTag::getId, t -> t, (a, b) -> a));

    List<FeedTagMapping> mappings = feedTagMappingMapper.selectList(null);
    if (mappings == null || mappings.isEmpty()) {
      return Collections.emptyMap();
    }

    Map<String, List<FeedTag>> result = new HashMap<>();
    for (FeedTagMapping mapping : mappings) {
      FeedTag tag = tagById.get(mapping.getTagId());
      if (tag == null) {
        continue;
      }
      String key = mappingKey(mapping.getFeedType(), mapping.getFeedId());
      result.computeIfAbsent(key, k -> new ArrayList<>()).add(tag);
    }
    return result;
  }

  public List<FeedTag> getTagsForFeed(FeedType feedType, String feedId) {
    String normalizedType = feedType != null ? feedType.name() : FeedType.CHANNEL.name();
    List<FeedTagMapping> mappings = feedTagMappingMapper.selectList(
        new LambdaQueryWrapper<FeedTagMapping>()
            .eq(FeedTagMapping::getFeedType, normalizedType)
            .eq(FeedTagMapping::getFeedId, feedId));
    if (mappings == null || mappings.isEmpty()) {
      return Collections.emptyList();
    }
    Map<String, FeedTag> tagById = listTags().stream()
        .collect(Collectors.toMap(FeedTag::getId, t -> t, (a, b) -> a));
    List<FeedTag> result = new ArrayList<>();
    for (FeedTagMapping mapping : mappings) {
      FeedTag tag = tagById.get(mapping.getTagId());
      if (tag != null) {
        result.add(tag);
      }
    }
    return result;
  }

  public void enrichFeedsWithTags(List<Feed> feeds) {
    if (feeds == null || feeds.isEmpty()) {
      return;
    }
    Map<String, List<FeedTag>> tagsMap = getTagsMapForFeeds(feeds);
    for (Feed feed : feeds) {
      String typeName = feed.getType() != null ? feed.getType().name() : FeedType.CHANNEL.name();
      List<FeedTag> feedTags = tagsMap.getOrDefault(mappingKey(typeName, feed.getId()), Collections.emptyList());
      feed.setTags(feedTags);
      feed.setTagIds(feedTags.stream().map(FeedTag::getId).toList());
    }
  }

  public void enrichFeedWithTags(Feed feed) {
    if (feed == null) {
      return;
    }
    enrichFeedsWithTags(Collections.singletonList(feed));
  }

  @Transactional
  public List<FeedTag> setFeedTags(FeedType feedType, String feedId, List<String> tagIdsOrSlugs,
      String source) {
    String normalizedType = feedType != null ? feedType.name() : FeedType.CHANNEL.name();
    feedTagMappingMapper.delete(
        new LambdaQueryWrapper<FeedTagMapping>()
            .eq(FeedTagMapping::getFeedType, normalizedType)
            .eq(FeedTagMapping::getFeedId, feedId));

    if (tagIdsOrSlugs == null || tagIdsOrSlugs.isEmpty()) {
      return Collections.emptyList();
    }

    List<FeedTag> allTags = listTags();
    Map<String, FeedTag> byIdOrSlug = new LinkedHashMap<>();
    for (FeedTag tag : allTags) {
      byIdOrSlug.put(tag.getId().toLowerCase(Locale.ROOT), tag);
      if (StringUtils.hasText(tag.getSlug())) {
        byIdOrSlug.put(tag.getSlug().toLowerCase(Locale.ROOT), tag);
      }
    }

    Set<String> selectedIds = new LinkedHashSet<>();
    for (String candidate : tagIdsOrSlugs) {
      if (!StringUtils.hasText(candidate)) continue;
      FeedTag matched = byIdOrSlug.get(candidate.trim().toLowerCase(Locale.ROOT));
      if (matched != null) {
        selectedIds.add(matched.getId());
      }
    }

    String resolvedSource = StringUtils.hasText(source) ? source.trim().toUpperCase(Locale.ROOT) : "MANUAL";
    LocalDateTime now = LocalDateTime.now();
    List<FeedTag> assigned = new ArrayList<>();
    for (String tagId : selectedIds) {
      FeedTagMapping mapping = FeedTagMapping.builder()
          .id(UUID.randomUUID().toString().replace("-", ""))
          .feedType(normalizedType)
          .feedId(feedId)
          .tagId(tagId)
          .source(resolvedSource)
          .createdAt(now)
          .build();
      feedTagMappingMapper.insert(mapping);
      for (FeedTag t : allTags) {
        if (Objects.equals(t.getId(), tagId)) {
          assigned.add(t);
          break;
        }
      }
    }
    return assigned;
  }

  @Transactional
  public List<FeedTag> applyTaxonomy(List<FeedTag> proposedTags, boolean replaceExisting) {
    if (proposedTags == null || proposedTags.isEmpty()) {
      throw new BusinessException("Tag list cannot be empty");
    }
    if (replaceExisting) {
      feedTagMappingMapper.delete(null);
      feedTagMapper.delete(null);
    }

    List<FeedTag> existingTags = listTags();
    Map<String, FeedTag> bySlug = new LinkedHashMap<>();
    for (FeedTag tag : existingTags) {
      if (StringUtils.hasText(tag.getSlug())) {
        bySlug.put(tag.getSlug().trim().toLowerCase(Locale.ROOT), tag);
      }
    }

    for (FeedTag candidate : proposedTags) {
      if (candidate == null || !StringUtils.hasText(candidate.getName())) {
        continue;
      }
      FeedTag normalized = normalizeTag(candidate, null);
      FeedTag existing = bySlug.get(normalized.getSlug());
      if (existing != null) {
        existing.setName(normalized.getName());
        existing.setDescription(normalized.getDescription());
        existing.setColor(normalized.getColor());
        existing.setUpdatedAt(LocalDateTime.now());
        feedTagMapper.updateById(existing);
      } else {
        normalized.setId("tag-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10));
        LocalDateTime now = LocalDateTime.now();
        normalized.setCreatedAt(now);
        normalized.setUpdatedAt(now);
        feedTagMapper.insert(normalized);
        bySlug.put(normalized.getSlug(), normalized);
      }
    }
    return listTags();
  }

  public static String mappingKey(String feedType, String feedId) {
    String normalizedType = StringUtils.hasText(feedType) ? feedType.trim().toUpperCase(Locale.ROOT) : "CHANNEL";
    return normalizedType + ":" + (feedId == null ? "" : feedId.trim());
  }

  private FeedTag normalizeTag(FeedTag input, FeedTag existing) {
    if (input == null || !StringUtils.hasText(input.getName())) {
      throw new BusinessException("Tag name cannot be empty");
    }
    String name = input.getName().trim();
    String rawSlug = StringUtils.hasText(input.getSlug()) ? input.getSlug().trim() : generateSlug(name);
    String slug = rawSlug.toLowerCase(Locale.ROOT);
    if (!SLUG_PATTERN.matcher(slug).matches()) {
      throw new BusinessException(
          "Tag slug must match ^[a-z0-9][a-z0-9-_]{0,47}$");
    }

    FeedTag collision = feedTagMapper.selectOne(
        new LambdaQueryWrapper<FeedTag>().eq(FeedTag::getSlug, slug));
    if (collision != null && (existing == null || !Objects.equals(collision.getId(), existing.getId()))) {
      throw new BusinessException("Tag slug already exists: " + slug);
    }

    String color = StringUtils.hasText(input.getColor()) ? input.getColor().trim().toLowerCase(Locale.ROOT) : "indigo";
    return FeedTag.builder()
        .name(name)
        .slug(slug)
        .description(StringUtils.hasText(input.getDescription()) ? input.getDescription().trim() : null)
        .color(color)
        .build();
  }

  private String generateSlug(String name) {
    String ascii = name.toLowerCase(Locale.ROOT)
        .replaceAll("[^a-z0-9]+", "-")
        .replaceAll("^-+|-+$", "");
    if (StringUtils.hasText(ascii)) {
      return ascii.length() > 40 ? ascii.substring(0, 40) : ascii;
    }
    return "tag-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
  }
}
