<script setup lang="ts">
import { ref, onMounted, computed } from "vue";
import axios from "axios";
import { VButton, VTag, VSpace, VDropdown, VDropdownItem, Toast } from "@halo-dev/components";
import PromptEditorDialog from "./PromptEditorDialog.vue";
import PromptTopicManager from "./PromptTopicManager.vue";
import { copyToClipboard, promptPageUrl, promptRawUrl, type PromptLinkKind } from "../utils/promptLinks";

const apiBase = "/apis/console.api.skill-showcase.halo.run/v1alpha1";

const prompts = ref<any[]>([]);
const topics = ref<any[]>([]);
const loading = ref(false);
const searchQuery = ref("");
const filterTopic = ref("");
const showEditor = ref(false);
const showTopicMgr = ref(false);
const editingPrompt = ref<any>(null);

const filteredPrompts = computed(() => {
  return prompts.value.filter((p) => {
    if (filterTopic.value && p.topic !== filterTopic.value) return false;
    if (searchQuery.value) {
      const q = searchQuery.value.toLowerCase();
      return (
        p.displayName?.toLowerCase().includes(q) ||
        p.content?.toLowerCase().includes(q) ||
        p.description?.toLowerCase().includes(q) ||
        p.tags?.some((t: string) => t.toLowerCase().includes(q))
      );
    }
    return true;
  });
});

async function fetchPrompts() {
  loading.value = true;
  try {
    const res = await axios.get(`${apiBase}/prompts`);
    prompts.value = res.data || [];
  } catch (e) {
    console.error("Failed to fetch prompts", e);
  } finally {
    loading.value = false;
  }
}

async function fetchTopics() {
  try {
    const res = await axios.get(`${apiBase}/prompt-topics`);
    topics.value = res.data || [];
  } catch (e) {
    console.error("Failed to fetch prompt topics", e);
  }
}

// 主题增删改名后，提示词的主题筛选和显示名都要跟着刷新
async function refreshAll() {
  await Promise.all([fetchPrompts(), fetchTopics()]);
}

function openCreate() {
  if (!topics.value.length) {
    Toast.info("请先创建一个主题");
    showTopicMgr.value = true;
    return;
  }
  editingPrompt.value = null;
  showEditor.value = true;
}

function openEdit(prompt: any) {
  editingPrompt.value = prompt;
  showEditor.value = true;
}

async function handleDelete(prompt: any) {
  if (!confirm(`确定删除提示词「${prompt.displayName}」吗？`)) return;
  try {
    await axios.delete(`${apiBase}/prompts/${prompt.name}`);
    Toast.success("已删除");
    await refreshAll();
  } catch (e) {
    Toast.error("删除失败");
  }
}

async function togglePublished(prompt: any) {
  try {
    const payload: any = {
      apiVersion: "skill-showcase.halo.run/v1alpha1",
      kind: "Prompt",
      metadata: {
        name: prompt.name,
        version: prompt.version || 1,
      },
      spec: toSpec(prompt, { published: !prompt.published }),
    };
    await axios.put(`${apiBase}/prompts/${prompt.name}`, payload);
    await refreshAll();
  } catch (e) {
    Toast.error("更新失败");
  }
}

// 只提交 spec 字段，不带 VO 里的 name / topicName 等派生字段
function toSpec(p: any, patch: Record<string, any>) {
  return {
    displayName: p.displayName,
    topic: p.topic,
    content: p.content,
    description: p.description,
    tags: p.tags || [],
    sourceName: p.sourceName,
    sourceUrl: p.sourceUrl,
    sortOrder: p.sortOrder ?? 0,
    published: p.published ?? true,
    createdAt: p.createdAt,
    updatedAt: p.updatedAt,
    ...patch,
  };
}

function getTopicName(topicId: string) {
  const topic = topics.value.find((t) => t.name === topicId);
  return topic?.displayName || topicId;
}

// 没填来源名称、只填了链接时，至少显示对方的主机名
function sourceLabel(prompt: any) {
  if (prompt.sourceName) return `来源：${prompt.sourceName}`;
  if (!prompt.sourceUrl) return "";
  try {
    return `来源：${new URL(prompt.sourceUrl).host}`;
  } catch {
    return "来源：链接";
  }
}

async function copyLink(prompt: any, kind: PromptLinkKind) {
  const url = kind === "raw" ? promptRawUrl(prompt.name) : promptPageUrl(prompt.name);
  if (!(await copyToClipboard(url))) {
    Toast.error("复制失败，请手动复制：" + url);
    return;
  }
  if (prompt.published === false) {
    Toast.warning("链接已复制；该提示词未发布，链接暂时打不开");
  } else {
    Toast.success("链接已复制");
  }
}

onMounted(refreshAll);
</script>

<template>
  <div class="prompt-list-tab">
    <div class="toolbar">
      <div class="toolbar-left">
        <h2 class="title">Prompt 收藏</h2>
      </div>
      <div class="toolbar-right">
        <select v-model="filterTopic" class="filter-select">
          <option value="">全部主题</option>
          <option v-for="topic in topics" :key="topic.name" :value="topic.name">
            {{ topic.displayName }}
          </option>
        </select>
        <input
          v-model="searchQuery"
          type="text"
          placeholder="搜索提示词..."
          class="search-input"
        />
        <VButton @click="showTopicMgr = true">主题管理</VButton>
        <VButton type="primary" @click="openCreate">+ 新增提示词</VButton>
      </div>
    </div>

    <div class="table-container">
      <table class="prompt-table">
        <thead>
          <tr>
            <th>标题</th>
            <th>主题</th>
            <th>标签</th>
            <th style="width: 80px">排序</th>
            <th style="width: 80px">发布</th>
            <th style="width: 250px; min-width: 250px">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-if="loading">
            <td colspan="6" class="loading-cell">加载中...</td>
          </tr>
          <tr v-else-if="filteredPrompts.length === 0">
            <td colspan="6" class="empty-cell">
              <template v-if="topics.length === 0">暂无主题，先点击「主题管理」创建一个主题</template>
              <template v-else>暂无提示词，点击「+ 新增提示词」添加</template>
            </td>
          </tr>
          <tr v-for="prompt in filteredPrompts" :key="prompt.name">
            <td>
              <div class="prompt-name">{{ prompt.displayName }}</div>
              <div class="prompt-summary">{{ prompt.description || prompt.content }}</div>
              <div v-if="sourceLabel(prompt)" class="prompt-source">{{ sourceLabel(prompt) }}</div>
            </td>
            <td>
              <VTag>{{ getTopicName(prompt.topic) }}</VTag>
            </td>
            <td>
              <div class="tags-cell">
                <span v-for="tag in (prompt.tags || []).slice(0, 3)" :key="tag" class="tag">
                  {{ tag }}
                </span>
                <span v-if="(prompt.tags?.length || 0) > 3" class="tag more">
                  +{{ prompt.tags.length - 3 }}
                </span>
              </div>
            </td>
            <td>{{ prompt.sortOrder ?? 0 }}</td>
            <td>
              <label class="switch">
                <input
                  type="checkbox"
                  :checked="prompt.published"
                  @change="togglePublished(prompt)"
                />
                <span class="slider"></span>
              </label>
            </td>
            <td>
              <VSpace spacing="sm" :wrap="true">
                <VButton size="sm" @click="openEdit(prompt)">编辑</VButton>
                <VButton size="sm" type="danger" @click="handleDelete(prompt)">
                  删除
                </VButton>
                <VDropdown placement="left-start" :distance="6">
                  <VButton size="sm">链接 ▾</VButton>
                  <template #popper>
                    <VDropdownItem @click="copyLink(prompt, 'page')">复制页面链接</VDropdownItem>
                    <VDropdownItem @click="copyLink(prompt, 'raw')">复制原文链接</VDropdownItem>
                  </template>
                </VDropdown>
              </VSpace>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <PromptEditorDialog
      v-if="showEditor"
      :prompt="editingPrompt"
      :topics="topics"
      @close="showEditor = false"
      @saved="async () => { await refreshAll(); showEditor = false; }"
    />

    <PromptTopicManager
      v-if="showTopicMgr"
      :topics="topics"
      @close="showTopicMgr = false"
      @changed="refreshAll"
    />
  </div>
</template>

<style scoped>
.prompt-list-tab {
  padding: 20px;
}
.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 20px;
  flex-wrap: wrap;
  gap: 12px;
}
.toolbar-left .title {
  font-size: 20px;
  font-weight: 600;
  margin: 0;
  color: var(--color-text, #111827);
}
.toolbar-right {
  display: flex;
  gap: 8px;
  align-items: center;
  flex-wrap: wrap;
}
.filter-select,
.search-input {
  padding: 6px 12px;
  border: 1px solid var(--color-border, #d1d5db);
  border-radius: 6px;
  font-size: 14px;
  background: var(--color-bg, #fff);
  color: var(--color-text, #111827);
}
.search-input {
  width: 200px;
}
.table-container {
  background: var(--color-bg, #fff);
  border-radius: 8px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.1);
  overflow: hidden;
}
.prompt-table {
  width: 100%;
  border-collapse: collapse;
}
.prompt-table th {
  text-align: left;
  padding: 12px;
  background: var(--color-gray-100, #f9fafb);
  border-bottom: 1px solid var(--color-divider, #e5e7eb);
  font-weight: 600;
  font-size: 13px;
  color: var(--color-text-secondary, #6b7280);
}
.prompt-table td {
  padding: 12px;
  border-bottom: 1px solid var(--color-divider, #f3f4f6);
  font-size: 14px;
  color: var(--color-text, #111827);
}
.prompt-table tr:hover {
  background: var(--color-gray-100, #f9fafb);
}
.loading-cell,
.empty-cell {
  text-align: center;
  padding: 40px 20px !important;
  color: var(--color-text-secondary, #9ca3af);
}
.prompt-name {
  font-weight: 500;
  color: var(--color-text, #111827);
}
.prompt-summary {
  font-size: 12px;
  color: var(--color-text-secondary, #6b7280);
  margin-top: 2px;
  max-width: 360px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.prompt-source {
  font-size: 12px;
  color: var(--color-text-secondary, #9ca3af);
  margin-top: 2px;
}
.tags-cell {
  display: flex;
  gap: 4px;
  flex-wrap: wrap;
}
.tag {
  padding: 2px 6px;
  background: var(--color-gray-100, #f3f4f6);
  color: var(--color-text, #374151);
  border-radius: 3px;
  font-size: 11px;
}
.tag.more {
  background: transparent;
  color: var(--color-text-secondary, #6b7280);
}
.switch {
  position: relative;
  display: inline-block;
  width: 40px;
  height: 22px;
}
.switch input {
  opacity: 0;
  width: 0;
  height: 0;
}
.slider {
  position: absolute;
  cursor: pointer;
  top: 0;
  left: 0;
  right: 0;
  bottom: 0;
  background-color: var(--color-border, #d1d5db);
  transition: 0.3s;
  border-radius: 22px;
}
.slider:before {
  position: absolute;
  content: "";
  height: 16px;
  width: 16px;
  left: 3px;
  bottom: 3px;
  background-color: #fff;
  transition: 0.3s;
  border-radius: 50%;
}
input:checked + .slider {
  background-color: var(--color-primary, #00b8a6);
}
input:checked + .slider:before {
  transform: translateX(18px);
}
</style>
