import React, { useCallback, useEffect, useState } from 'react';
import {
  ActionIcon,
  Alert,
  Badge,
  Box,
  Button,
  Checkbox,
  Divider,
  Group,
  Modal,
  Paper,
  Progress,
  Select,
  Slider,
  Stack,
  Switch,
  Text,
  Textarea,
  TextInput,
} from '@mantine/core';
import { IconPlus, IconSparkles, IconTag, IconTrash, IconWorldSearch } from '@tabler/icons-react';
import { useTranslation } from 'react-i18next';
import { API, showError, showSuccess } from '../helpers/index.js';

const TAG_COLOR_OPTIONS = [
  { value: 'indigo', label: 'Indigo' },
  { value: 'blue', label: 'Blue' },
  { value: 'cyan', label: 'Cyan' },
  { value: 'teal', label: 'Teal' },
  { value: 'green', label: 'Green' },
  { value: 'orange', label: 'Orange' },
  { value: 'pink', label: 'Pink' },
  { value: 'grape', label: 'Grape' },
  { value: 'violet', label: 'Violet' },
];

const TagManagerModal = ({ opened, onClose, onTagsChanged, llmEnabled = false }) => {
  const { t } = useTranslation();
  const [tags, setTags] = useState([]);
  const [loading, setLoading] = useState(false);
  const [name, setName] = useState('');
  const [slug, setSlug] = useState('');
  const [description, setDescription] = useState('');
  const [color, setColor] = useState('indigo');
  const [creating, setCreating] = useState(false);

  // Global Taxonomy Suggestion state
  const [targetTagCount, setTargetTagCount] = useState(10);
  const [suggestLoading, setSuggestLoading] = useState(false);
  const [proposedTags, setProposedTags] = useState([]);
  const [selectedSlugs, setSelectedSlugs] = useState([]);
  const [replaceExisting, setReplaceExisting] = useState(true);
  const [applyingTaxonomy, setApplyingTaxonomy] = useState(false);

  // Async Batch Scan status
  const [batchStatus, setBatchStatus] = useState(null);
  const [startingScan, setStartingScan] = useState(false);

  const loadTags = useCallback(async () => {
    setLoading(true);
    try {
      const res = await API.get('/api/ai/tags');
      if (res.data?.code === 200 && Array.isArray(res.data.data)) {
        setTags(res.data.data);
      }
    } catch {
      showError('Failed to load tags');
    } finally {
      setLoading(false);
    }
  }, []);

  const fetchBatchStatus = useCallback(async () => {
    try {
      const res = await API.get('/api/ai/feeds/batch-status');
      if (res.data?.code === 200 && res.data.data) {
        setBatchStatus(res.data.data);
        return res.data.data;
      }
    } catch {
      // Ignore transient status poll error
    }
    return null;
  }, []);

  useEffect(() => {
    if (!opened) return;
    loadTags().then();
    fetchBatchStatus().then();
  }, [opened, loadTags, fetchBatchStatus]);

  useEffect(() => {
    if (!opened || !batchStatus?.running) return undefined;
    const timer = setInterval(async () => {
      const next = await fetchBatchStatus();
      if (next && !next.running) {
        clearInterval(timer);
        if (onTagsChanged) onTagsChanged();
        showSuccess(
          t('batch_ai_tag_result', {
            defaultValue: 'Scanned {{processed}} feeds (succeeded {{succeeded}}, failed {{failed}})',
            processed: next.processed ?? 0,
            succeeded: next.succeeded ?? 0,
            failed: next.failed ?? 0,
          }),
        );
      }
    }, 1200);
    return () => clearInterval(timer);
  }, [opened, batchStatus?.running, fetchBatchStatus, onTagsChanged, t]);

  const handleCreateTag = async () => {
    if (!name.trim()) {
      showError(t('tag_name_required', { defaultValue: 'Please enter a tag name' }));
      return;
    }
    setCreating(true);
    try {
      const res = await API.post('/api/ai/tags', {
        name: name.trim(),
        slug: slug.trim() || null,
        description: description.trim() || null,
        color: color || 'indigo',
      });
      if (res.data?.code !== 200) {
        showError(res.data?.msg || 'Failed to create tag');
        return;
      }
      setName('');
      setSlug('');
      setDescription('');
      setColor('indigo');
      await loadTags();
      if (onTagsChanged) onTagsChanged();
      showSuccess(t('tag_created_success', { defaultValue: 'Tag added to closed vocabulary' }));
    } catch {
      showError('Failed to create tag');
    } finally {
      setCreating(false);
    }
  };

  const handleDeleteTag = async (id) => {
    try {
      const res = await API.delete(`/api/ai/tags/${id}`);
      if (res.data?.code !== 200) {
        showError(res.data?.msg || 'Failed to delete tag');
        return;
      }
      setTags((prev) => prev.filter((item) => item.id !== id));
      if (onTagsChanged) onTagsChanged();
      showSuccess(t('tag_deleted_success', { defaultValue: 'Tag deleted' }));
    } catch {
      showError('Failed to delete tag');
    }
  };

  const handleGlobalSuggest = async () => {
    setSuggestLoading(true);
    try {
      const res = await API.post('/api/ai/tags/suggest-global', { targetCount: targetTagCount });
      if (res.data?.code !== 200 || !res.data.data) {
        showError(res.data?.msg || 'Global AI tag discovery failed');
        return;
      }
      const list = res.data.data.proposedTags || [];
      setProposedTags(list);
      setSelectedSlugs(list.map((item) => item.slug));
      showSuccess(
        t('global_suggest_done', {
          defaultValue: 'Proposed {{tags}} tags across {{feeds}} feeds',
          tags: list.length,
          feeds: res.data.data.feedCount ?? 0,
        }),
      );
    } catch {
      showError('Global AI tag discovery failed');
    } finally {
      setSuggestLoading(false);
    }
  };

  const handleStartScan = async (onlyUntagged) => {
    setStartingScan(true);
    try {
      const res = await API.post('/api/ai/feeds/batch-analyze', { onlyUntagged });
      if (res.data?.code !== 200 || !res.data.data) {
        showError(res.data?.msg || 'Failed to start AI scan');
        return;
      }
      setBatchStatus(res.data.data);
      if (!res.data.data.running && res.data.data.total === 0) {
        showSuccess(
          t('batch_scan_none_needed', { defaultValue: 'No matching feeds need scanning.' }),
        );
      }
    } catch {
      showError('Failed to start AI scan');
    } finally {
      setStartingScan(false);
    }
  };

  const handleApplyAndScanAll = async (alsoScanAll) => {
    const chosen = proposedTags.filter((tag) => selectedSlugs.includes(tag.slug));
    if (chosen.length === 0) {
      showError(t('select_at_least_one_tag', { defaultValue: 'Please select at least one tag' }));
      return;
    }
    setApplyingTaxonomy(true);
    try {
      const res = await API.post('/api/ai/tags/apply-taxonomy', {
        replaceExisting,
        tags: chosen,
      });
      if (res.data?.code !== 200) {
        showError(res.data?.msg || 'Failed to apply taxonomy');
        return;
      }
      setProposedTags([]);
      await loadTags();
      if (onTagsChanged) onTagsChanged();
      showSuccess(t('taxonomy_applied_success', { defaultValue: 'Closed tag taxonomy updated' }));
      if (alsoScanAll) {
        await handleStartScan(false);
      }
    } catch {
      showError('Failed to apply taxonomy');
    } finally {
      setApplyingTaxonomy(false);
    }
  };

  const scanPercent =
    batchStatus?.total > 0 ? Math.round((batchStatus.processed / batchStatus.total) * 100) : 0;

  return (
    <Modal
      opened={opened}
      onClose={onClose}
      size="xl"
      title={
        <Group gap="xs">
          <IconTag size={18} />
          <Text fw={600}>
            {t('tag_manager_title', { defaultValue: 'Closed-Set Tag Taxonomy & AI Full Scan' })}
          </Text>
        </Group>
      }
    >
      <Stack gap="sm">
        <Text size="xs" c="dimmed">
          {t('tag_manager_hint', {
            defaultValue:
              'Define a fixed closed tag set so AI never invents random words. Use Global Discovery below to let the LLM see all your channels together first and propose balanced categories.',
          })}
        </Text>

        {/* Global Discovery + Async Full Scan Panel */}
        <Paper withBorder p="sm" radius="md" bg="var(--mantine-color-default-hover)">
          <Stack gap="xs">
            <Group justify="space-between" align="center" wrap="wrap">
              <Group gap="xs">
                <IconWorldSearch size={16} color="var(--mantine-color-violet-6)" />
                <Text size="sm" fw={600}>
                  {t('global_taxonomy_title', {
                    defaultValue: 'Step 1 · AI Global Taxonomy Discovery',
                  })}
                </Text>
              </Group>
              <Badge size="xs" variant="light" color="violet">
                {t('global_target_count_badge', {
                  defaultValue: 'Target {{count}} tags',
                  count: targetTagCount,
                })}
              </Badge>
            </Group>

            <Slider
              min={4}
              max={18}
              step={1}
              value={targetTagCount}
              onChange={setTargetTagCount}
              marks={[
                { value: 4, label: '4' },
                { value: 8, label: '8' },
                { value: 12, label: '12' },
                { value: 18, label: '18' },
              ]}
              mb="sm"
            />

            <Group justify="space-between" wrap="wrap" gap="xs">
              <Button
                size="xs"
                variant="light"
                color="violet"
                leftSection={<IconWorldSearch size={14} />}
                loading={suggestLoading}
                disabled={!llmEnabled}
                onClick={handleGlobalSuggest}
              >
                {t('ai_global_suggest_btn', {
                  defaultValue: 'Scan All Feeds & Suggest Closed Tags',
                })}
              </Button>

              <Group gap="xs" wrap="wrap">
                <Button
                  size="xs"
                  variant="filled"
                  color="indigo"
                  leftSection={<IconSparkles size={14} />}
                  loading={startingScan}
                  disabled={!llmEnabled || Boolean(batchStatus?.running)}
                  onClick={() => handleStartScan(false)}
                >
                  {t('ai_full_scan_all_btn', { defaultValue: 'Full Scan All Feeds' })}
                </Button>
                <Button
                  size="xs"
                  variant="light"
                  color="blue"
                  loading={startingScan}
                  disabled={!llmEnabled || Boolean(batchStatus?.running)}
                  onClick={() => handleStartScan(true)}
                >
                  {t('ai_batch_tag_untagged', { defaultValue: 'Scan Untagged Only' })}
                </Button>
              </Group>
            </Group>

            {!llmEnabled ? (
              <Alert color="orange" variant="light" py={6}>
                <Text size="xs">
                  {t('llm_enable_first_hint', {
                    defaultValue: 'Enable & save your LLM Provider in Settings to run Global Discovery or Full Scan.',
                  })}
                </Text>
              </Alert>
            ) : null}

            {batchStatus && (batchStatus.running || batchStatus.finishedAt) ? (
              <Paper withBorder p="xs" radius="sm" bg="var(--mantine-color-body)">
                <Stack gap={4}>
                  <Group justify="space-between">
                    <Text size="xs" fw={600}>
                      {batchStatus.running
                        ? t('ai_scan_running_label', {
                            defaultValue: 'Scanning {{processed}} / {{total}} · {{title}}',
                            processed: batchStatus.processed ?? 0,
                            total: batchStatus.total ?? 0,
                            title: batchStatus.currentFeedTitle || '...',
                          })
                        : t('ai_scan_finished_label', {
                            defaultValue:
                              'Scan complete: {{succeeded}} succeeded, {{failed}} failed, {{skipped}} skipped',
                            succeeded: batchStatus.succeeded ?? 0,
                            failed: batchStatus.failed ?? 0,
                            skipped: batchStatus.skipped ?? 0,
                          })}
                    </Text>
                    <Text size="xs" c="dimmed" ff="monospace">
                      {scanPercent}%
                    </Text>
                  </Group>
                  <Progress
                    value={batchStatus.running ? scanPercent : 100}
                    color={batchStatus.running ? 'indigo' : batchStatus.failed > 0 ? 'orange' : 'green'}
                    animated={Boolean(batchStatus.running)}
                    size="sm"
                  />
                  {batchStatus.lastError ? (
                    <Text size="xs" c="red">
                      {batchStatus.lastError}
                    </Text>
                  ) : null}
                </Stack>
              </Paper>
            ) : null}

            {proposedTags.length > 0 ? (
              <Paper withBorder p="xs" radius="sm" bg="var(--mantine-color-body)">
                <Stack gap="xs">
                  <Group justify="space-between" wrap="wrap">
                    <Text size="xs" fw={600}>
                      {t('global_proposed_preview', {
                        defaultValue: 'Proposed Closed-Set Tags ({{count}})',
                        count: proposedTags.length,
                      })}
                    </Text>
                    <Switch
                      size="xs"
                      checked={replaceExisting}
                      onChange={(e) => setReplaceExisting(e.currentTarget.checked)}
                      label={t('replace_existing_tags_switch', {
                        defaultValue: 'Replace existing taxonomy',
                      })}
                    />
                  </Group>
                  <Stack gap={4} mah={200} style={{ overflowY: 'auto' }}>
                    {proposedTags.map((tag) => {
                      const checked = selectedSlugs.includes(tag.slug);
                      return (
                        <Group key={tag.slug} align="flex-start" wrap="nowrap" gap="xs">
                          <Checkbox
                            mt={2}
                            size="xs"
                            checked={checked}
                            onChange={(e) => {
                              const on = e.currentTarget.checked;
                              setSelectedSlugs((prev) =>
                                on ? [...prev, tag.slug] : prev.filter((s) => s !== tag.slug),
                              );
                            }}
                          />
                          <Box style={{ minWidth: 0 }}>
                            <Group gap={6}>
                              <Badge size="xs" color={tag.color || 'indigo'} variant="light">
                                {tag.name}
                              </Badge>
                              <Text size="xs" c="dimmed" ff="monospace">
                                {tag.slug}
                              </Text>
                            </Group>
                            {tag.description ? (
                              <Text size="xs" c="dimmed">
                                {tag.description}
                              </Text>
                            ) : null}
                          </Box>
                        </Group>
                      );
                    })}
                  </Stack>
                  <Group justify="flex-end" gap="xs">
                    <Button
                      size="xs"
                      variant="default"
                      loading={applyingTaxonomy}
                      onClick={() => handleApplyAndScanAll(false)}
                    >
                      {t('apply_taxonomy_only', { defaultValue: 'Apply Tags Only' })}
                    </Button>
                    <Button
                      size="xs"
                      color="violet"
                      leftSection={<IconSparkles size={14} />}
                      loading={applyingTaxonomy}
                      onClick={() => handleApplyAndScanAll(true)}
                    >
                      {t('apply_taxonomy_and_scan_all', {
                        defaultValue: 'Apply Tags & Full Scan All Feeds',
                      })}
                    </Button>
                  </Group>
                </Stack>
              </Paper>
            ) : null}
          </Stack>
        </Paper>

        {/* Manual Add Tag */}
        <Paper withBorder p="sm" radius="md">
          <Stack gap="xs">
            <Text size="xs" fw={600}>
              {t('add_new_tag', { defaultValue: 'Add Allowed Tag Manually' })}
            </Text>
            <Group grow align="flex-start">
              <TextInput
                size="xs"
                label={t('tag_name_label', { defaultValue: 'Tag Name' })}
                placeholder={t('tag_name_placeholder', { defaultValue: 'e.g. AI Agents' })}
                value={name}
                onChange={(e) => setName(e.currentTarget.value)}
              />
              <TextInput
                size="xs"
                label={t('tag_slug_label', { defaultValue: 'Slug (Optional)' })}
                placeholder="ai-agents"
                value={slug}
                onChange={(e) => setSlug(e.currentTarget.value.toLowerCase())}
              />
              <Select
                size="xs"
                label={t('tag_color_label', { defaultValue: 'Color' })}
                data={TAG_COLOR_OPTIONS}
                value={color}
                onChange={(v) => setColor(v || 'indigo')}
              />
            </Group>
            <Textarea
              size="xs"
              label={t('tag_description_label', { defaultValue: 'Semantic Scope (Guides LLM)' })}
              placeholder={t('tag_description_placeholder', {
                defaultValue: 'Describe what channels belong in this category...',
              })}
              minRows={2}
              value={description}
              onChange={(e) => setDescription(e.currentTarget.value)}
            />
            <Group justify="flex-end">
              <Button
                size="xs"
                leftSection={<IconPlus size={14} />}
                loading={creating}
                onClick={handleCreateTag}
              >
                {t('add_tag_btn', { defaultValue: 'Add Tag' })}
              </Button>
            </Group>
          </Stack>
        </Paper>

        <Divider />

        {loading ? (
          <Text size="xs" c="dimmed">
            {t('loading')}...
          </Text>
        ) : (
          <Stack gap={6} mah={220} style={{ overflowY: 'auto' }}>
            {tags.map((tag) => (
              <Paper key={tag.id} withBorder px="sm" py="xs" radius="sm">
                <Group justify="space-between" align="flex-start" wrap="nowrap">
                  <Box style={{ minWidth: 0 }}>
                    <Group gap="xs" wrap="wrap">
                      <Badge color={tag.color || 'indigo'} variant="light" size="sm">
                        {tag.name}
                      </Badge>
                      <Text size="xs" c="dimmed" ff="monospace">
                        {tag.slug}
                      </Text>
                    </Group>
                    {tag.description ? (
                      <Text size="xs" c="dimmed" mt={2}>
                        {tag.description}
                      </Text>
                    ) : null}
                  </Box>
                  <ActionIcon
                    size="sm"
                    color="red"
                    variant="subtle"
                    onClick={() => handleDeleteTag(tag.id)}
                  >
                    <IconTrash size={14} />
                  </ActionIcon>
                </Group>
              </Paper>
            ))}
          </Stack>
        )}

        <Group justify="flex-end">
          <Button variant="default" size="xs" onClick={onClose}>
            {t('close')}
          </Button>
        </Group>
      </Stack>
    </Modal>
  );
};

export default TagManagerModal;
