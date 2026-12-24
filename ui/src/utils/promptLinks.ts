/**
 * 提示词的两种对外链接。
 *
 * - 页面链接：主题里用 skill.html 模板的页面，打开是这条提示词的独立视图。
 *   是真实路径而不是 hash：发到聊天软件时抓取方拿得到这条提示词自己的标题。
 *   本站这个页面的 slug 是 /skill，换主题页 slug 时改 PROMPT_PAGE_PATH。
 * - 原文链接：由插件自己提供，text/plain 原样返回正文，可以直接丢给 AI 工具或 curl。
 */
const PROMPT_PAGE_PATH = "/skill";

export type PromptLinkKind = "page" | "raw";

export function promptPageUrl(name: string) {
  return `${window.location.origin}${PROMPT_PAGE_PATH}/p/${encodeURIComponent(name)}`;
}

export function promptRawUrl(name: string) {
  return `${window.location.origin}/showcase-api/prompts/${encodeURIComponent(name)}/raw`;
}

/** 复制到剪贴板；非安全上下文（http）或浏览器拒绝授权时回退 textarea。 */
export async function copyToClipboard(text: string): Promise<boolean> {
  if (navigator.clipboard?.writeText) {
    try {
      await navigator.clipboard.writeText(text);
      return true;
    } catch {
      // 走下面的回退方案
    }
  }
  const ta = document.createElement("textarea");
  ta.value = text;
  ta.setAttribute("readonly", "");
  ta.style.position = "fixed";
  ta.style.opacity = "0";
  document.body.appendChild(ta);
  ta.select();
  let ok = false;
  try {
    ok = document.execCommand("copy");
  } catch {
    ok = false;
  }
  document.body.removeChild(ta);
  return ok;
}
