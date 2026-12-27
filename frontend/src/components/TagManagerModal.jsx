import React, { useEffect, useState } from 'react';
import {
  ActionIcon,
  Badge,
  Box,
  Button,
  Divider,
  Group,
  Modal,
  Paper,
  Select,
  Stack,
  Text,
  Textarea,
  TextInput,
} from '@mantine/core';
import { IconPlus, IconSparkles, IconTag, IconTrash } from '@tabler/icons-react';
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
  const [batchRunning, setBatchRunning] = useState(false);

  const loadTags = async () => {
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
  };

  useEffect(() => {
    if (opened) {
      loadTags().then();
    }
  }, [opened]);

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

  const handleBatchAnalyze = async (onlyUntagged) => {
    setBatchRunning(true);
    try {
      const res = await API.post('/api/ai/feeds/batch-analyze', { onlyUntagged });
      if (res.data?.code !== 200) {
        showError(res.data?.msg || 'Batch AI tagging failed');
        return;
      }
      const stats = res.data.data || {};
      showSuccess(
        t('batch_ai_tag_result', {
          defaultValue: 'Processed {{processed}} feeds (skipped {{skipped}}, failed {{failed}})',
          processed: stats.processed ?? 0,
          skipped: stats.skipped ?? 0,
          failed: stats.failed ?? 0,
        }),
      );
      if (onTagsChanged) onTagsChanged();
    } catch {
      showError('Batch AI tagging failed');
    } finally {
      setBatchRunning(false);
    }
  };

  return (
    <Modal
      opened={opened}
      onClose={onClose}
      size="lg"
      title={
        <Group gap="xs">
          <IconTag size={18} />
          <Text fw={600}>
            {t('tag_manager_title', { defaultValue: 'Closed-Set Tag Taxonomy' })}
          </Text>
        </Group>
      }
    >
      <Stack gap="sm">
        <Text size="xs" c="dimmed">
          {t('tag_manager_hint', {
            defaultValue:
              'Define the fixed allowed tags and semantic descriptions. When AI tagging runs, the LLM may ONLY choose from this pre-defined list (never arbitrary words).',
          })}
        </Text>

        {llmEnabled ? (
          <Group justify="flex-end" gap="xs">
            <Button
              size="xs"
              variant="light"
              color="violet"
              leftSection={<IconSparkles size={14} />}
              loading={batchRunning}
              onClick={() => handleBatchAnalyze(true)}
            >
              {t('ai_batch_tag_untagged', { defaultValue: 'AI Auto-Tag Untagged Feeds' })}
            </Button>
          </Group>
        ) : null}

        <Paper withBorder p="sm" radius="md">
          <Stack gap="xs">
            <Text size="xs" fw={600}>
              {t('add_new_tag', { defaultValue: 'Add Allowed Tag' })}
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
          <Stack gap={6} mah={280} style={{ overflowY: 'auto' }}>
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
