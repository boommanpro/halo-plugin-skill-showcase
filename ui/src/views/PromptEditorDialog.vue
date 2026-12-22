<script setup lang="ts">
import { ref, computed, watch } from "vue";
import axios from "axios";
import { VButton, Toast } from "@halo-dev/components";

const props = defineProps<{
  prompt: any;
  topics: any[];
}>();

const emit = defineEmits<{
  (e: "close"): void;
  (e: "saved"): void;
}>();

const apiBase = "/apis/console.api.skill-showcase.halo.run/v1alpha1";

const isEdit = computed(() => !!props.prompt?.name);
const saving = ref(false);

function emptyForm() {
  return {
    displayName: "",
    topic: props.topics[0]?.name || "",
    description: "",
    content: "",
    tags: [] as string[],
    tagInput: "",
    sourceName: "",
    sourceUrl: "",
    sortOrder: 0,
    published: true,
  };
}

const form = ref(emptyForm());

watch(
  () => props.prompt,
  (p) => {
    if (p) {
      form.value = {
        displayName: p.displayName || "",
        topic: p.topic || "",
        description: p.description || "",
        content: p.content || "",
        tags: [...(p.tags || [])],
        tagInput: "",
        sourceName: p.sourceName || "",
        sourceUrl: p.sourceUrl || "",
        sortOrder: p.sortOrder ?? 0,
        published: p.published ?? true,
      };
    } else {
      form.value = emptyForm();
    }
  },
  { immediate: true }
);

function addTag() {
  const tag = form.value.tagInput.trim();
  if (tag && !form.value.tags.includes(tag)) {
    form.value.tags.push(tag);
  }
  form.value.tagInput = "";
}

function removeTag(tag: string) {
  const idx = form.value.tags.indexOf(tag);
  if (idx >= 0) form.value.tags.splice(idx, 1);
}

function generateSlug(text: string): string {
  const asciiSlug = text
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "")
    .substring(0, 40);
  return asciiSlug || "prompt";
}

async function save() {
  if (!form.value.displayName.trim()) {
    alert("请输入提示词标题");
    return;
  }
  if (!form.value.topic) {
    alert("请选择主题");
    return;
  }
  if (!form.value.content.trim()) {
    alert("请输入提示词正文");
    return;
  }
  saving.value = true;
  try {
    const slug = generateSlug(form.value.displayName);
    const timestamp = Date.now().toString(36);
    const payload: any = {
      apiVersion: "skill-showcase.halo.run/v1alpha1",
      kind: "Prompt",
      metadata: isEdit.value
        ? { name: props.prompt.name, version: props.prompt?.version || 1 }
        : { generateName: `${slug}-${timestamp}-` },
      spec: {
        displayName: form.value.displayName,
        topic: form.value.topic,
        content: form.value.content,
        description: form.value.description,
        tags: form.value.tags,
        sourceName: form.value.sourceName,
        sourceUrl: form.value.sourceUrl,
        sortOrder: form.value.sortOrder,
        published: form.value.published,
      },
    };

    if (isEdit.value) {
      await axios.put(`${apiBase}/prompts/${props.prompt.name}`, payload);
    } else {
      await axios.post(`${apiBase}/prompts`, payload);
    }
    Toast.success("保存成功");
    emit("saved");
  } catch (e: any) {
    Toast.error("保存失败: " + errorMessage(e, "保存失败"));
  } finally {
    saving.value = false;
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
        <h3>{{ isEdit ? "编辑提示词" : "新增提示词" }}</h3>
        <button class="close-btn" @click="emit('close')">&times;</button>
      </div>
      <div class="dialog-body">
        <div class="form-group">
          <label>标题 *</label>
          <input v-model="form.displayName" type="text" placeholder="例如：周报生成器" />
        </div>
        <div class="form-row">
          <div class="form-group">
            <label>主题 *</label>
            <select v-model="form.topic">
              <option value="">请选择主题</option>
              <option v-for="topic in topics" :key="topic.name" :value="topic.name">
                {{ topic.displayName }}
              </option>
            </select>
          </div>
          <div class="form-group">
            <label>排序</label>
            <input v-model.number="form.sortOrder" type="number" />
          </div>
        </div>
        <div class="form-group">
          <label>说明</label>
          <textarea
            v-model="form.description"
            rows="2"
            placeholder="适用场景、使用心得等，显示在正文上方"
          ></textarea>
        </div>
        <div class="form-group">
          <label>提示词正文 *</label>
          <div class="editor-wrapper">
            <textarea
              v-model="form.content"
              rows="12"
              placeholder="粘贴或输入提示词正文，访客可一键复制"
              class="code-editor"
            ></textarea>
          </div>
        </div>
        <div class="form-group">
          <label>标签（回车添加，点 × 删除）</label>
          <div class="tags-input">
            <span v-for="tag in form.tags" :key="tag" class="tag-chip">
              {{ tag }}
              <button type="button" @click="removeTag(tag)">×</button>
            </span>
            <input
              v-model="form.tagInput"
              type="text"
              placeholder="输入标签后按回车"
              @keyup.enter.prevent="addTag"
            />
          </div>
        </div>
        <div class="form-row">
          <div class="form-group">
            <label>来源名称</label>
            <input
              v-model="form.sourceName"
              type="text"
              placeholder="例如：炼金台 @Timojoy713"
            />
          </div>
          <div class="form-group">
            <label>来源链接</label>
            <input v-model="form.sourceUrl" type="text" placeholder="https://... （可选）" />
          </div>
        </div>
        <div class="form-group checkbox">
          <label>
            <input type="checkbox" v-model="form.published" />
            <span>立即发布（前台可见）</span>
          </label>
        </div>
      </div>
      <div class="dialog-footer">
        <VButton :disabled="saving" @click="emit('close')">取消</VButton>
        <VButton type="primary" :disabled="saving" @click="save">
          {{ saving ? "保存中..." : "保存" }}
        </VButton>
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
  width: 640px;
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
.form-group {
  margin-bottom: 16px;
}
.form-group label {
  display: block;
  margin-bottom: 6px;
  font-size: 14px;
  font-weight: 500;
  color: var(--color-text, #374151);
}
.form-group input[type="text"],
.form-group input[type="number"],
.form-group select,
.form-group textarea {
  width: 100%;
  padding: 8px 12px;
  border: 1px solid var(--color-border, #d1d5db);
  border-radius: 6px;
  font-size: 14px;
  box-sizing: border-box;
  font-family: inherit;
  background: var(--color-bg, #fff);
  color: var(--color-text, #111827);
}
.form-group textarea {
  resize: vertical;
}
.form-group.checkbox label {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  color: var(--color-text, #111827);
}
.form-row {
  display: flex;
  gap: 12px;
}
.form-row .form-group {
  flex: 1;
}
.tags-input {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  padding: 8px;
  border: 1px solid var(--color-border, #d1d5db);
  border-radius: 6px;
  min-height: 38px;
  align-items: center;
}
.tag-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 8px;
  background: var(--color-gray-100, #f3f4f6);
  color: var(--color-primary, #00b8a6);
  border-radius: 4px;
  font-size: 13px;
}
.tag-chip button {
  background: none;
  border: none;
  color: var(--color-primary, #00b8a6);
  cursor: pointer;
  font-size: 14px;
  line-height: 1;
}
.tags-input input {
  border: none;
  outline: none;
  font-size: 14px;
  flex: 1;
  min-width: 100px;
  background: transparent;
  color: var(--color-text, #111827);
}
.editor-wrapper {
  border: 1px solid var(--color-border, #d1d5db);
  border-radius: 6px;
  overflow: hidden;
}
.code-editor {
  width: 100%;
  padding: 12px;
  border: none;
  font-family: "Menlo", "Monaco", "Courier New", monospace;
  font-size: 13px;
  line-height: 1.6;
  resize: vertical;
  box-sizing: border-box;
  min-height: 240px;
  background: var(--color-bg, #fff);
  color: var(--color-text, #111827);
}
.dialog-footer {
  display: flex;
  justify-content: flex-end;
  gap: 12px;
  padding: 16px 24px;
  border-top: 1px solid var(--color-divider, #e5e7eb);
}
</style>
