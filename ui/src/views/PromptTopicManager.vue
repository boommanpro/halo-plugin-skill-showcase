<script setup lang="ts">
import { ref } from "vue";
import axios from "axios";
import { VButton, Toast } from "@halo-dev/components";

const props = defineProps<{
  topics: any[];
}>();

const emit = defineEmits<{
  (e: "close"): void;
  (e: "changed"): void;
}>();

const apiBase = "/apis/console.api.skill-showcase.halo.run/v1alpha1";

const saving = ref(false);

const showForm = ref(false);
const isEditing = ref(false);
const editingName = ref("");
const form = ref({
  displayName: "",
  description: "",
  icon: "📂",
  color: "#3b82f6",
  sortOrder: 0,
});

function openCreate() {
  isEditing.value = false;
  form.value = { displayName: "", description: "", icon: "📂", color: "#3b82f6", sortOrder: 0 };
  showForm.value = true;
}

function openEdit(topic: any) {
  isEditing.value = true;
  editingName.value = topic.name;
  form.value = {
    displayName: topic.displayName || "",
    description: topic.description || "",
    icon: topic.icon || "📂",
    color: topic.color || "#3b82f6",
    sortOrder: topic.sortOrder ?? 0,
  };
  showForm.value = true;
}

function cancelForm() {
  showForm.value = false;
}

function generateSlug(text: string): string {
  const asciiSlug = text
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "")
    .substring(0, 40);
  return asciiSlug || "topic";
}

async function save() {
  if (!form.value.displayName.trim()) {
    alert("请输入主题名称");
    return;
  }
  saving.value = true;
  try {
    const slug = generateSlug(form.value.displayName);
    const timestamp = Date.now().toString(36);
    const payload: any = {
      apiVersion: "skill-showcase.halo.run/v1alpha1",
      kind: "PromptTopic",
      metadata: isEditing.value
        ? { name: editingName.value }
        : { generateName: `${slug}-${timestamp}-` },
      spec: form.value,
    };
    if (isEditing.value) {
      await axios.put(`${apiBase}/prompt-topics/${editingName.value}`, payload);
    } else {
      await axios.post(`${apiBase}/prompt-topics`, payload);
    }
    showForm.value = false;
    emit("changed");
  } catch (e: any) {
    Toast.error("保存失败: " + errorMessage(e, "保存失败"));
  } finally {
    saving.value = false;
  }
}

async function deleteTopic(topic: any) {
  if (!confirm(`确定删除主题「${topic.displayName}」吗？`)) return;
  try {
    await axios.delete(`${apiBase}/prompt-topics/${topic.name}`);
    emit("changed");
  } catch (e: any) {
    Toast.error("删除失败: " + errorMessage(e, "删除失败"));
  }
}

// 后端校验失败时返回 { detail }，其余情况尽量取出可读的信息
function errorMessage(e: any, fallback: string) {
  const data = e.response?.data;
  if (typeof data === "string") return data;
  return data?.detail || data?.message || e.message || fallback;
}
</script>

<template>
  <div class="dialog-overlay" @click.self="emit('close')">
    <div class="dialog">
      <div class="dialog-header">
        <h3>主题管理</h3>
        <button class="close-btn" @click="emit('close')">&times;</button>
      </div>
      <div class="dialog-body">
        <div v-if="showForm" class="form-area">
          <div class="form-row">
            <div class="form-group">
              <label>主题名称 *</label>
              <input v-model="form.displayName" type="text" placeholder="显示名称" />
            </div>
            <div class="form-group">
              <label>描述</label>
              <input v-model="form.description" type="text" placeholder="可选" />
            </div>
          </div>
          <div class="form-row">
            <div class="form-group">
              <label>图标</label>
              <input v-model="form.icon" type="text" placeholder="emoji" class="icon-input" />
            </div>
            <div class="form-group">
              <label>颜色</label>
              <input v-model="form.color" type="color" class="color-input" />
            </div>
            <div class="form-group">
              <label>排序</label>
              <input v-model.number="form.sortOrder" type="number" placeholder="0" />
            </div>
          </div>
          <div class="form-actions">
            <VButton :disabled="saving" @click="save">
              {{ saving ? "保存中..." : "保存" }}
            </VButton>
            <VButton @click="cancelForm">取消</VButton>
          </div>
        </div>
        <div v-else class="toolbar">
          <span class="hint">共 {{ props.topics.length }} 个主题</span>
          <VButton type="primary" @click="openCreate">+ 新增主题</VButton>
        </div>

        <div class="topic-list" v-if="props.topics.length > 0 && !showForm">
          <div
            v-for="topic in props.topics"
            :key="topic.name"
            class="topic-row"
            :style="{ borderLeftColor: topic.color || '#3b82f6' }"
          >
            <div class="topic-icon">{{ topic.icon || "📂" }}</div>
            <div class="topic-info">
              <div class="topic-name">{{ topic.displayName }}</div>
              <div class="topic-desc" v-if="topic.description">{{ topic.description }}</div>
            </div>
            <span class="topic-count">{{ topic.promptCount ?? 0 }} 条提示词</span>
            <div class="topic-actions">
              <VButton size="sm" @click="openEdit(topic)">编辑</VButton>
              <VButton
                size="sm"
                type="danger"
                :disabled="(topic.promptCount ?? 0) > 0"
                :title="(topic.promptCount ?? 0) > 0 ? '请先删除该主题下的提示词' : ''"
                @click="deleteTopic(topic)"
              >
                删除
              </VButton>
            </div>
          </div>
        </div>
        <div v-if="props.topics.length === 0 && !showForm" class="empty">
          暂无主题，点击"新增主题"创建
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.dialog-overlay {
  position: fixed;
  top: 0;
  left: 0;
  right: 0;
  bottom: 0;
  background: rgba(0, 0, 0, 0.5);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 1000;
}
.dialog {
  background: var(--color-bg, #fff);
  border-radius: 12px;
  width: 560px;
  max-height: 90vh;
  overflow-y: auto;
  box-shadow: 0 20px 60px rgba(0, 0, 0, 0.3);
}
.dialog-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 20px 24px;
  border-bottom: 1px solid var(--color-divider, #e5e7eb);
}
.dialog-header h3 {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
  color: var(--color-text, #111827);
}
.close-btn {
  background: none;
  border: none;
  font-size: 24px;
  cursor: pointer;
  color: var(--color-text-secondary, #6b7280);
}
.dialog-body {
  padding: 20px 24px;
}
.form-area {
  background: var(--color-gray-100, #f9fafb);
  border-radius: 8px;
  padding: 16px;
  margin-bottom: 16px;
}
.form-row {
  display: flex;
  gap: 12px;
  margin-bottom: 12px;
}
.form-group {
  flex: 1;
}
.form-group label {
  display: block;
  margin-bottom: 4px;
  font-size: 13px;
  font-weight: 500;
  color: var(--color-text, #374151);
}
.form-group input {
  width: 100%;
  padding: 6px 10px;
  border: 1px solid var(--color-border, #d1d5db);
  border-radius: 6px;
  font-size: 14px;
  box-sizing: border-box;
  background: var(--color-bg, #fff);
  color: var(--color-text, #111827);
}
.icon-input {
  width: 80px;
  text-align: center;
}
.color-input {
  width: 48px;
  height: 32px;
  padding: 2px;
  border: 1px solid var(--color-border, #d1d5db);
  border-radius: 6px;
  cursor: pointer;
}
.form-actions {
  display: flex;
  gap: 12px;
  justify-content: flex-end;
}
.toolbar {
  display: flex;
  gap: 12px;
  margin-bottom: 16px;
  align-items: center;
}
.toolbar .hint {
  color: var(--color-text-secondary, #6b7280);
  font-size: 14px;
}
.topic-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.topic-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 16px;
  border: 1px solid var(--color-divider, #e5e7eb);
  border-left: 4px solid;
  border-radius: 8px;
  background: var(--color-gray-100, #fafafa);
}
.topic-icon {
  font-size: 24px;
}
.topic-info {
  flex: 1;
  min-width: 0;
}
.topic-name {
  font-weight: 500;
  color: var(--color-text, #111827);
}
.topic-desc {
  font-size: 12px;
  color: var(--color-text-secondary, #6b7280);
  margin-top: 2px;
}
.topic-count {
  font-size: 12px;
  color: var(--color-text-secondary, #6b7280);
  white-space: nowrap;
}
.topic-actions {
  display: flex;
  gap: 8px;
}
.empty {
  text-align: center;
  padding: 40px 20px;
  color: var(--color-text-secondary, #9ca3af);
}
</style>
