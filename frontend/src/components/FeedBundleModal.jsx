import React, { useEffect, useMemo, useState } from 'react';
import {
  Badge,
  Box,
  Button,
  Divider,
  Group,
  Modal,
  MultiSelect,
  Paper,
  SegmentedControl,
  Select,
  Slider,
  Stack,
  Switch,
  TagsInput,
  Text,
  Textarea,
  TextInput,
} from '@mantine/core';
import { IconSparkles, IconTrash } from '@tabler/icons-react';
import { useTranslation } from 'react-i18next';
import { API, showError, showSuccess } from '../helpers/index.js';
import { PODCAST_LANGUAGE_OPTIONS } from '../constants/podcastLanguages.js';

const parseCsv = (raw) =>
  !raw
    ? []
    : String(raw)
        .split(',')
        .map((item) => item.trim())
        .filter(Boolean);

const formatCsv = (arr) => (Array.isArray(arr) && arr.length > 0 ? arr.join(',') : null);

const EMPTY_FORM = {
  title: '',
  slug: '',
  description: '',
  language: '',
  mode: 'AUTO',
  accessMode: 'INHERIT',
  maxEpisodes: 300,
  ruleSources: [],
  ruleFeedTypes: [],
  ruleDownloadTypes: [],
  ruleTitleInclude: [],
  ruleTitleExclude: [],
  ruleTagIds: [],
  ruleAutoDownloadOnly: false,
  includeFeedKeys: [],
  excludeFeedKeys: [],
};

const FeedBundleModal = ({
  opened,
  onClose,
  bundle = null,
  feeds = [],
  onSaved,
  onDeleted,
}) => {
  const { t } = useTranslation();
  const isEditing = Boolean(bundle?.id);
  const [form, setForm] = useState(EMPTY_FORM);
  const [saving, setSaving] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [previewResult, setPreviewResult] = useState({ count: 0, feeds: [] });
  const [previewLoading, setPreviewLoading] = useState(false);
  const [availableTags, setAvailableTags] = useState([]);

  useEffect(() => {
    if (!opened) return;
    API.get('/api/ai/tags')
      .then((res) => {
        if (res.data?.code === 200 && Array.isArray(res.data.data)) {
          setAvailableTags(res.data.data);
        }
      })
      .catch(() => {});
  }, [opened]);

  useEffect(() => {
    if (!opened) return;
    if (bundle?.id) {
      setForm({
        title: bundle.title || '',
        slug: bundle.slug || '',
        description: bundle.description || '',
        language: bundle.language || '',
        mode: bundle.mode || 'AUTO',
        accessMode: bundle.accessMode || 'INHERIT',
        maxEpisodes: bundle.maxEpisodes || 300,
        ruleSources: parseCsv(bundle.ruleSources),
        ruleFeedTypes: parseCsv(bundle.ruleFeedTypes),
        ruleDownloadTypes: parseCsv(bundle.ruleDownloadTypes),
        ruleTitleInclude: parseCsv(bundle.ruleTitleInclude),
        ruleTitleExclude: parseCsv(bundle.ruleTitleExclude),
        ruleTagIds: parseCsv(bundle.ruleTagIds),
        ruleAutoDownloadOnly: Boolean(bundle.ruleAutoDownloadOnly),
        includeFeedKeys: parseCsv(bundle.includeFeedKeys),
        excludeFeedKeys: parseCsv(bundle.excludeFeedKeys),
      });
    } else {
      setForm(EMPTY_FORM);
    }
  }, [opened, bundle]);

  const feedOptions = useMemo(
    () =>
      (feeds || [])
        .filter((f) => {
          const type = String(f?.type || '').toUpperCase();
          return type === 'CHANNEL' || type === 'PLAYLIST';
        })
        .map((f) => {
          const type = String(f.type || 'CHANNEL').toUpperCase();
          const source = String(f.source || 'YOUTUBE').toUpperCase();
          const dl = String(f.downloadType || 'AUDIO').toUpperCase();
          return {
            value: `${type}:${f.id}`,
            label: `${f.customTitle || f.title} (${source} · ${type} · ${dl})`,
          };
        }),
    [feeds],
  );

  const buildPayload = (state) => ({
    title: state.title.trim(),
    slug: state.slug.trim() || null,
    description: state.description.trim() || null,
    language: state.language || null,
    mode: state.mode,
    accessMode: state.accessMode,
    maxEpisodes: state.maxEpisodes,
    ruleSources: formatCsv(state.ruleSources),
    ruleFeedTypes: formatCsv(state.ruleFeedTypes),
    ruleDownloadTypes: formatCsv(state.ruleDownloadTypes),
    ruleTitleInclude: formatCsv(state.ruleTitleInclude),
    ruleTitleExclude: formatCsv(state.ruleTitleExclude),
    ruleTagIds: formatCsv(state.ruleTagIds),
    ruleAutoDownloadOnly: Boolean(state.ruleAutoDownloadOnly),
    includeFeedKeys: formatCsv(state.includeFeedKeys),
    excludeFeedKeys: formatCsv(state.excludeFeedKeys),
  });

  useEffect(() => {
    if (!opened) return undefined;
    const timer = setTimeout(async () => {
      setPreviewLoading(true);
      try {
        const res = await API.post('/api/feed/bundle/preview', buildPayload(form));
        if (res.data?.code === 200 && res.data.data) {
          setPreviewResult(res.data.data);
        }
      } catch {
        // Keep previous preview on transient errors
      } finally {
        setPreviewLoading(false);
      }
    }, 220);
    return () => clearTimeout(timer);
  }, [opened, form]);

  const handleSave = async () => {
    if (!form.title.trim()) {
      showError(t('bundle_title_required', { defaultValue: 'Please enter a bundle title' }));
      return;
    }
    setSaving(true);
    try {
      const payload = buildPayload(form);
      const res = isEditing
        ? await API.put(`/api/feed/bundle/${bundle.id}`, payload)
        : await API.post('/api/feed/bundle', payload);
      if (res.data?.code !== 200) {
        showError(res.data?.msg || 'Failed to save bundle');
        return;
      }
      showSuccess(
        isEditing
          ? t('bundle_updated_success', { defaultValue: 'Aggregation feed updated' })
          : t('bundle_created_success', { defaultValue: 'Aggregation feed created' }),
      );
      if (onSaved) {
        onSaved(res.data.data);
      }
      onClose();
    } catch {
      showError('Failed to save aggregation feed');
    } finally {
      setSaving(false);
    }
  };

  const handleDelete = async () => {
    if (!isEditing) return;
    setDeleting(true);
    try {
      const res = await API.delete(`/api/feed/bundle/${bundle.id}`);
      if (res.data?.code !== 200) {
        showError(res.data?.msg || 'Failed to delete bundle');
        return;
      }
      showSuccess(t('bundle_deleted_success', { defaultValue: 'Aggregation feed deleted' }));
      if (onDeleted) {
        onDeleted(bundle.id);
      }
      onClose();
    } catch {
      showError('Failed to delete aggregation feed');
    } finally {
      setDeleting(false);
    }
  };

  const showRulesSection = form.mode === 'AUTO' || form.mode === 'HYBRID';
  const showManualInclude = form.mode === 'MANUAL' || form.mode === 'HYBRID';
  const showManualExclude = form.mode === 'HYBRID';

  return (
    <Modal
      opened={opened}
      onClose={onClose}
      size="lg"
      title={
        <Group gap="xs">
          <IconSparkles size={18} />
          <Text fw={600}>
            {isEditing
              ? t('bundle_modal_edit_title', { defaultValue: 'Edit Aggregation Feed' })
              : t('bundle_modal_create_title', { defaultValue: 'New Aggregation Feed' })}
          </Text>
        </Group>
      }
    >
      <Stack gap="sm">
        <Group grow align="flex-start">
          <TextInput
            label={t('bundle_title_label', { defaultValue: 'Bundle Name' })}
            placeholder={t('bundle_title_placeholder', { defaultValue: 'e.g. AI & Tech Audio' })}
            value={form.title}
            onChange={(e) => setForm({ ...form, title: e.currentTarget.value })}
            required
          />
          <TextInput
            label={t('bundle_slug_label', { defaultValue: 'Custom Slug (Optional)' })}
            placeholder="ai-tech"
            description={`/api/rss/bundle/${form.slug.trim() || '<auto-id>'}.xml`}
            value={form.slug}
            onChange={(e) => setForm({ ...form, slug: e.currentTarget.value.toLowerCase() })}
          />
        </Group>

        <Textarea
          label={t('description', { defaultValue: 'Description' })}
          placeholder={t('bundle_description_placeholder', {
            defaultValue: 'Optional description shown in Podcast apps',
          })}
          minRows={2}
          value={form.description}
          onChange={(e) => setForm({ ...form, description: e.currentTarget.value })}
        />

        <Group grow align="flex-start">
          <Select
            label={t('podcast_language')}
            placeholder={t('select_podcast_language')}
            data={PODCAST_LANGUAGE_OPTIONS}
            value={form.language || ''}
            onChange={(val) => setForm({ ...form, language: val || '' })}
            searchable
            clearable
          />
          <Box>
            <Text size="sm" fw={500} mb={4}>
              {t('rss_access_policy_title', { defaultValue: 'API Key Policy' })}
            </Text>
            <SegmentedControl
              fullWidth
              size="xs"
              value={form.accessMode}
              onChange={(val) => setForm({ ...form, accessMode: val })}
              data={[
                {
                  value: 'PUBLIC',
                  label: t('access_mode_public_short', { defaultValue: 'Public (No Key)' }),
                },
                {
                  value: 'INHERIT',
                  label: t('access_mode_inherit', { defaultValue: 'Inherit' }),
                },
                {
                  value: 'PRIVATE',
                  label: t('access_mode_private_short', { defaultValue: 'API Key' }),
                },
              ]}
            />
          </Box>
        </Group>

        <Box>
          <Group justify="space-between" mb={4}>
            <Text size="sm" fw={500}>
              {t('bundle_max_episodes_label', { defaultValue: 'Max Episodes in RSS' })}
            </Text>
            <Badge variant="light" color="blue">
              {form.maxEpisodes}
            </Badge>
          </Group>
          <Slider
            min={20}
            max={1000}
            step={10}
            value={form.maxEpisodes}
            onChange={(val) => setForm({ ...form, maxEpisodes: val })}
            marks={[
              { value: 50, label: '50' },
              { value: 300, label: '300' },
              { value: 600, label: '600' },
              { value: 1000, label: '1000' },
            ]}
            mb="md"
          />
        </Box>

        <Divider />

        <Box>
          <Text size="sm" fw={500} mb={4}>
            {t('bundle_mode_label', { defaultValue: 'Feed Matching Mode' })}
          </Text>
          <SegmentedControl
            fullWidth
            size="xs"
            value={form.mode}
            onChange={(val) => setForm({ ...form, mode: val })}
            data={[
              {
                value: 'AUTO',
                label: t('bundle_mode_auto', { defaultValue: 'Auto Rules (Dynamic)' }),
              },
              {
                value: 'MANUAL',
                label: t('bundle_mode_manual', { defaultValue: 'Manual Pick' }),
              },
              {
                value: 'HYBRID',
                label: t('bundle_mode_hybrid', { defaultValue: 'Auto + Overrides' }),
              },
            ]}
          />
        </Box>

        {showRulesSection ? (
          <Paper withBorder p="sm" radius="md">
            <Stack gap="xs">
              <Text size="xs" c="dimmed">
                {t('bundle_auto_rule_hint', {
                  defaultValue:
                    'Leave a rule empty to match all. Newly subscribed channels matching these rules will join automatically.',
                })}
              </Text>
              <Group grow align="flex-start">
                <MultiSelect
                  label={t('bundle_rule_sources', { defaultValue: 'Sources' })}
                  placeholder={t('all', { defaultValue: 'All' })}
                  data={[
                    { value: 'YOUTUBE', label: 'YouTube' },
                    { value: 'BILIBILI', label: 'BiliBili' },
                  ]}
                  value={form.ruleSources}
                  onChange={(val) => setForm({ ...form, ruleSources: val })}
                  clearable
                />
                <MultiSelect
                  label={t('bundle_rule_feed_types', { defaultValue: 'Feed Types' })}
                  placeholder={t('all', { defaultValue: 'All' })}
                  data={[
                    { value: 'CHANNEL', label: t('feed_type_channel') },
                    { value: 'PLAYLIST', label: t('feed_type_playlist') },
                  ]}
                  value={form.ruleFeedTypes}
                  onChange={(val) => setForm({ ...form, ruleFeedTypes: val })}
                  clearable
                />
                <MultiSelect
                  label={t('download_type', { defaultValue: 'Download Type' })}
                  placeholder={t('all', { defaultValue: 'All' })}
                  data={[
                    { value: 'AUDIO', label: t('audio', { defaultValue: 'Audio' }) },
                    { value: 'VIDEO', label: t('video', { defaultValue: 'Video' }) },
                  ]}
                  value={form.ruleDownloadTypes}
                  onChange={(val) => setForm({ ...form, ruleDownloadTypes: val })}
                  clearable
                />
              </Group>
              <Group grow align="flex-start">
                <TagsInput
                  label={t('bundle_rule_title_include', { defaultValue: 'Title Include Keywords' })}
                  placeholder={t('enter_keyword_and_press_enter', {
                    defaultValue: 'Enter keyword + Enter',
                  })}
                  value={form.ruleTitleInclude}
                  onChange={(val) => setForm({ ...form, ruleTitleInclude: val })}
                />
                <TagsInput
                  label={t('bundle_rule_title_exclude', { defaultValue: 'Title Exclude Keywords' })}
                  placeholder={t('enter_keyword_and_press_enter', {
                    defaultValue: 'Enter keyword + Enter',
                  })}
                  value={form.ruleTitleExclude}
                  onChange={(val) => setForm({ ...form, ruleTitleExclude: val })}
                />
              </Group>
              <MultiSelect
                label={t('bundle_rule_tags_label', { defaultValue: 'Closed-Set Topic Tags' })}
                placeholder={t('bundle_rule_tags_placeholder', {
                  defaultValue: 'Select allowed tags to automatically aggregate matching feeds...',
                })}
                data={availableTags.map((tag) => ({
                  value: tag.id,
                  label: `${tag.name} (${tag.slug})`,
                }))}
                value={form.ruleTagIds}
                onChange={(val) => setForm({ ...form, ruleTagIds: val })}
                searchable
                clearable
              />
              <Switch
                label={t('bundle_rule_auto_download_only', {
                  defaultValue: 'Only include feeds with Auto-Download enabled',
                })}
                checked={form.ruleAutoDownloadOnly}
                onChange={(e) =>
                  setForm({ ...form, ruleAutoDownloadOnly: e.currentTarget.checked })
                }
              />
            </Stack>
          </Paper>
        ) : null}

        {showManualInclude ? (
          <MultiSelect
            label={
              form.mode === 'MANUAL'
                ? t('bundle_manual_select_feeds', { defaultValue: 'Included Feeds' })
                : t('bundle_hybrid_force_include', { defaultValue: 'Force Include Feeds' })
            }
            placeholder={t('bundle_select_feeds_placeholder', {
              defaultValue: 'Search and select channels or playlists...',
            })}
            data={feedOptions}
            value={form.includeFeedKeys}
            onChange={(val) => setForm({ ...form, includeFeedKeys: val })}
            searchable
            clearable
          />
        ) : null}

        {showManualExclude ? (
          <MultiSelect
            label={t('bundle_hybrid_force_exclude', { defaultValue: 'Force Exclude Feeds' })}
            placeholder={t('bundle_select_feeds_placeholder', {
              defaultValue: 'Exclude specific feeds even if matched by rules...',
            })}
            data={feedOptions}
            value={form.excludeFeedKeys}
            onChange={(val) => setForm({ ...form, excludeFeedKeys: val })}
            searchable
            clearable
          />
        ) : null}

        <Paper withBorder p="xs" radius="md" bg="var(--mantine-color-default-hover)">
          <Group justify="space-between" mb={4}>
            <Text size="xs" fw={600}>
              {t('bundle_matched_preview_title', {
                defaultValue: 'Matched Feeds Preview ({{count}})',
                count: previewResult?.count ?? 0,
              })}
            </Text>
            {previewLoading ? (
              <Text size="xs" c="dimmed">
                {t('loading')}...
              </Text>
            ) : null}
          </Group>
          {previewResult?.feeds?.length > 0 ? (
            <Group gap={6} wrap="wrap">
              {previewResult.feeds.slice(0, 12).map((item) => (
                <Badge key={item.key} size="xs" variant="light" color="indigo">
                  {item.title}
                </Badge>
              ))}
              {previewResult.feeds.length > 12 ? (
                <Badge size="xs" variant="outline" color="gray">
                  +{previewResult.feeds.length - 12}
                </Badge>
              ) : null}
            </Group>
          ) : (
            <Text size="xs" c="dimmed">
              {t('bundle_no_matched_feeds', {
                defaultValue: 'No subscribed feeds match the current criteria.',
              })}
            </Text>
          )}
        </Paper>

        <Group justify="space-between" mt="xs">
          {isEditing ? (
            <Button
              color="red"
              variant="subtle"
              leftSection={<IconTrash size={14} />}
              loading={deleting}
              onClick={handleDelete}
            >
              {t('delete')}
            </Button>
          ) : (
            <Box />
          )}
          <Group gap="xs">
            <Button variant="default" onClick={onClose}>
              {t('cancel')}
            </Button>
            <Button loading={saving} onClick={handleSave}>
              {t('save')}
            </Button>
          </Group>
        </Group>
      </Stack>
    </Modal>
  );
};

export default FeedBundleModal;
