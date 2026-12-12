<script setup lang="ts">
import { ref, watch } from 'vue'
import { EditorContent, useEditor, type Editor } from '@tiptap/vue-3'
import StarterKit from '@tiptap/starter-kit'
import Image from '@tiptap/extension-image'
import { fileList, upload, type FileEntry } from '../api/system'
import { noticeImageSources } from './notice-image-sources'
import { decodeNoticeImage, prepareNoticeImage } from './notice-image-upload'

const props = defineProps<{ html: string; text: string; noticeId?: string; disabled?: boolean }>()
const emit = defineEmits<{ change: [html: string, text: string] }>()
const linkOpen = ref(false)
const linkValue = ref('')
const linkError = ref('')
let linkSelection: { from: number; to: number } | undefined
const isWebAddress = (value: string) => /^https?:\/\/[^/\s]+\S*$/i.test(value)
const imageOpen = ref(false)
const imageMode = ref<'upload' | 'address' | 'existing'>('upload')
const imageFile = ref<File>()
const imageAlt = ref('')
const imageAddress = ref('')
const selectedImage = ref('')
const imageError = ref('')
const uploading = ref(false)
const images = ref<FileEntry[]>([])
const imagePage = ref(1)
const imageTotal = ref(0)
let uploadKey = ''
let imagePosition = 0
const imageSource = (id: string) => '/api/v1/me/files/' + id + '/content'
const NoticeImage = Image.extend({
  addAttributes() {
    return {
      ...this.parent?.(),
      fileId: {
        default: null,
        parseHTML: (element) => element.getAttribute('data-file-id'),
        renderHTML: (attributes) =>
          attributes.fileId ? { 'data-file-id': attributes.fileId } : {},
      },
    }
  },
})
const editor = useEditor({
  extensions: [
    NoticeImage.configure({
      allowBase64: false,
      HTMLAttributes: { referrerpolicy: 'no-referrer' },
    }),
    StarterKit.configure({
      heading: { levels: [2, 3] },
      link: {
        defaultProtocol: 'https',
        openOnClick: false,
        isAllowedUri: isWebAddress,
      },
      code: false,
      codeBlock: false,
      strike: false,
      horizontalRule: false,
    }),
  ],
  editable: !props.disabled,
  editorProps: {
    attributes: { role: 'textbox', 'aria-label': '通知富文本正文', 'aria-multiline': 'true' },
    handlePaste: (_view, event) => {
      const file = Array.from(event.clipboardData?.files || []).find((item) =>
        item.type.startsWith('image/'),
      )
      const value = event.clipboardData?.getData('text/plain').trim()
      if (!file && !value?.startsWith('data:image/')) return false
      openImage()
      if (file) setImageFile(file)
      else {
        imageMode.value = 'address'
        imageAddress.value = value || ''
      }
      return true
    },
  },
  content: (props.html &&
    noticeImageSources(props.html, (id) =>
      props.noticeId ? '/api/v1/notices/' + props.noticeId + '/images/' + id : imageSource(id),
    )) || {
    type: 'doc',
    content: props.text.split(/\r?\n/).map((text) => ({
      type: 'paragraph',
      ...(text ? { content: [{ type: 'text', text }] } : {}),
    })),
  },
  onUpdate: ({ editor: value }) => emitContent(value),
  onCreate: ({ editor: value }) => emitContent(value),
})

function emitContent(value: Pick<Editor, 'getText' | 'getHTML'>) {
  const text = value.getText()
  emit(
    'change',
    value.getHTML(),
    text.trim()
      ? text
      : value.getText({
          textSerializers: { image: ({ node }) => node.attrs.alt || '' },
        }),
  )
}

watch(
  () => props.disabled,
  (disabled) => editor.value?.setEditable(!disabled),
)

/** 链接操作使用当前光标位置，服务端仍统一清洗链接。 */
function link() {
  if (!editor.value) return
  const { from, to } = editor.value.state.selection
  linkSelection = { from, to }
  linkValue.value = editor.value.getAttributes('link').href || ''
  linkError.value = ''
  linkOpen.value = true
}

function saveLink() {
  const value = linkValue.value.trim()
  if (value && !isWebAddress(value)) {
    linkError.value = '请输入完整的 HTTP 或 HTTPS 地址'
    return
  }
  if (!editor.value || !linkSelection) return
  const command = editor.value.chain().setTextSelection(linkSelection).extendMarkRange('link')
  if (value) command?.setLink({ href: value }).run()
  else command?.unsetLink().run()
  linkOpen.value = false
}

function openImage() {
  imagePosition = editor.value?.state.selection.to || 0
  imageFile.value = undefined
  imageAlt.value = ''
  imageAddress.value = ''
  selectedImage.value = ''
  imageError.value = ''
  imageMode.value = 'upload'
  uploadKey = window.crypto.randomUUID()
  imageOpen.value = true
}

function setImageFile(file?: File) {
  imageFile.value = file
  uploadKey = window.crypto.randomUUID()
  if (file) imageAlt.value = file.name.slice(0, 180)
}

function addressChanged() {
  uploadKey = window.crypto.randomUUID()
}

function pickImage(event: Event) {
  if (event.target instanceof window.HTMLInputElement) setImageFile(event.target.files?.[0])
}

async function loadImages() {
  try {
    const result = await fileList(false, imagePage.value, { status: 'READY' })
    images.value = result.records.filter(
      (file) => file.mediaType === 'image/png' || file.mediaType === 'image/jpeg',
    )
    imageTotal.value = result.total
  } catch (error) {
    imageError.value = (error as Error).message
  }
}

watch([imageMode, imagePage], () => {
  if (imageMode.value === 'existing') void loadImages()
})

/** 外链留在正文内，上传与 Base64 导入则只保存私有文件标识。 */
async function insertImage() {
  if (!editor.value || uploading.value) return
  const alt = imageAlt.value.trim()
  if (!alt) {
    imageError.value = '请填写图片的替代文字'
    return
  }
  uploading.value = true
  imageError.value = ''
  try {
    const address = imageAddress.value.trim()
    let id = imageMode.value === 'existing' ? selectedImage.value : ''
    if (
      imageMode.value === 'upload' ||
      (imageMode.value === 'address' && address.startsWith('data:'))
    ) {
      const file = imageMode.value === 'upload' ? imageFile.value : await decodeNoticeImage(address)
      if (!file) throw new Error('请选择要插入的图片')
      const uploaded = await upload(await prepareNoticeImage(file), uploadKey)
      if (uploaded.status !== 'READY') throw new Error('图片上传尚未完成')
      id = uploaded.id
    }
    if (!id && (imageMode.value !== 'address' || !isWebAddress(address)))
      throw new Error('请选择图片或填写完整的 HTTP、HTTPS 图片地址')
    const inserted = editor.value?.commands.insertContentAt(imagePosition, {
      type: 'image',
      attrs: { src: id ? imageSource(id) : address, alt, fileId: id || null },
    })
    if (!inserted) throw new Error('无法在当前位置插入图片')
    imageOpen.value = false
  } catch (error) {
    imageError.value = (error as Error).message
  } finally {
    uploading.value = false
  }
}
</script>

<template>
  <div v-if="editor" class="notice-editor">
    <div class="editor-tools" role="group" aria-label="正文格式">
      <div class="tool-group">
        <el-button
          size="small"
          :disabled="disabled"
          :aria-pressed="editor.isActive('heading', { level: 2 })"
          @click="editor.chain().focus().toggleHeading({ level: 2 }).run()"
          >二级标题</el-button
        >
        <el-button
          size="small"
          :disabled="disabled"
          :aria-pressed="editor.isActive('heading', { level: 3 })"
          @click="editor.chain().focus().toggleHeading({ level: 3 }).run()"
          >三级标题</el-button
        >
        <el-button
          size="small"
          :disabled="disabled"
          @click="editor.chain().focus().setParagraph().run()"
          >段落</el-button
        >
      </div>
      <span class="tool-divider" aria-hidden="true" />
      <div class="tool-group">
        <el-button
          size="small"
          :disabled="disabled"
          :aria-pressed="editor.isActive('bold')"
          @click="editor.chain().focus().toggleBold().run()"
          >加粗</el-button
        >
        <el-button
          size="small"
          :disabled="disabled"
          :aria-pressed="editor.isActive('italic')"
          @click="editor.chain().focus().toggleItalic().run()"
          >斜体</el-button
        >
        <el-button
          size="small"
          :disabled="disabled"
          :aria-pressed="editor.isActive('underline')"
          @click="editor.chain().focus().toggleUnderline().run()"
          >下划线</el-button
        >
      </div>
      <span class="tool-divider" aria-hidden="true" />
      <div class="tool-group">
        <el-button
          size="small"
          :disabled="disabled"
          :aria-pressed="editor.isActive('bulletList')"
          @click="editor.chain().focus().toggleBulletList().run()"
          >无序列表</el-button
        >
        <el-button
          size="small"
          :disabled="disabled"
          :aria-pressed="editor.isActive('orderedList')"
          @click="editor.chain().focus().toggleOrderedList().run()"
          >有序列表</el-button
        >
        <el-button
          size="small"
          :disabled="disabled"
          :aria-pressed="editor.isActive('blockquote')"
          @click="editor.chain().focus().toggleBlockquote().run()"
          >引用</el-button
        >
      </div>
      <span class="tool-divider" aria-hidden="true" />
      <div class="tool-group">
        <el-button size="small" :disabled="disabled" @mousedown.prevent @click="link">链接</el-button>
        <el-button size="small" :disabled="disabled" @mousedown.prevent @click="openImage"
          >插入图片</el-button
        >
      </div>
      <span class="tool-divider" aria-hidden="true" />
      <div class="tool-group">
        <el-button
          size="small"
          :disabled="disabled || !editor.can().undo()"
          @click="editor.chain().focus().undo().run()"
          >撤销</el-button
        >
        <el-button
          size="small"
          :disabled="disabled || !editor.can().redo()"
          @click="editor.chain().focus().redo().run()"
          >重做</el-button
        >
      </div>
    </div>

    <EditorContent :editor="editor" class="notice-format" />

    <el-dialog v-model="linkOpen" title="编辑链接" width="min(460px, 94vw)" append-to-body>
      <el-form label-position="top" @submit.prevent="saveLink">
        <el-form-item label="链接地址" :error="linkError">
          <el-input v-model="linkValue" placeholder="http:// 或 https://" @input="linkError = ''" />
          <small class="muted">留空保存可移除当前链接。</small>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="linkOpen = false">取消</el-button>
        <el-button type="primary" @click="saveLink">保存链接</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="imageOpen"
      title="插入图片"
      width="min(520px, 94vw)"
      append-to-body
      :close-on-click-modal="!uploading"
      :close-on-press-escape="!uploading"
      :show-close="!uploading"
    >
      <el-alert v-if="imageError" :title="imageError" type="error" :closable="false" />
      <el-form label-position="top" :disabled="uploading" @submit.prevent="insertImage">
        <el-form-item label="图片来源">
          <el-radio-group v-model="imageMode">
            <el-radio value="upload">上传</el-radio>
            <el-radio value="existing">我的文件</el-radio>
            <el-radio value="address">外链或 Base64</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="imageMode === 'upload'" label="图片文件">
          <input
            type="file"
            aria-label="图片文件"
            accept="image/png,image/jpeg,image/svg+xml,.svg"
            @change="pickImage"
          />
        </el-form-item>
        <el-form-item v-else-if="imageMode === 'address'" label="图片地址">
          <el-input v-model="imageAddress" type="textarea" :rows="2" @input="addressChanged" />
        </el-form-item>
        <el-form-item v-else label="我的图片">
          <el-select v-model="selectedImage" filterable style="width: 100%">
            <el-option v-for="file in images" :key="file.id" :label="file.name" :value="file.id" />
          </el-select>
          <el-pagination
            v-model:current-page="imagePage"
            :page-size="20"
            :total="imageTotal"
            layout="prev, pager, next"
          />
        </el-form-item>
        <el-form-item label="替代文字" required>
          <el-input v-model="imageAlt" maxlength="180" placeholder="简要说明图片内容" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="uploading" @click="imageOpen = false">取消</el-button>
        <el-button type="primary" :loading="uploading" @click="insertImage">插入正文</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.notice-editor {
  width: 100%;
  min-width: 0;
  border: 1px solid var(--border);
  border-radius: var(--workbench-radius);
  background: var(--workbench-surface);
  overflow: hidden;
  transition: border-color 0.14s ease, box-shadow 0.14s ease;
}
.notice-editor:focus-within {
  border-color: var(--primary);
  box-shadow: 0 0 0 3px var(--focus);
}
.editor-tools {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  padding: 8px 10px;
  border-bottom: 1px solid var(--weak-border);
  background: var(--canvas);
}
.tool-group {
  display: inline-flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px;
}
.tool-divider {
  width: 1px;
  height: 18px;
  background: var(--border);
}
.editor-tools .el-button {
  margin: 0;
  border-color: transparent;
  background: transparent;
  color: var(--muted);
  font-weight: 500;
}
.editor-tools .el-button:hover:not(:disabled) {
  background: var(--workbench-subtle);
  color: var(--text);
}
.editor-tools [aria-pressed='true'] {
  background: var(--workbench-selected);
  color: var(--primary);
  border-color: var(--badge-brand-border);
  font-weight: 600;
}
.notice-format :deep(.ProseMirror) {
  min-height: 220px;
  padding: 14px 16px;
  outline: none;
  color: var(--text);
  line-height: 1.7;
}
.notice-format :deep(.ProseMirror h2) {
  font-size: 18px;
  font-weight: 650;
  margin: 14px 0 8px;
}
.notice-format :deep(.ProseMirror h3) {
  font-size: 15px;
  font-weight: 650;
  margin: 12px 0 6px;
}
.notice-format :deep(.ProseMirror blockquote) {
  margin: 10px 0;
  padding: 6px 14px;
  border-left: 3px solid var(--primary);
  background: var(--canvas);
  color: var(--muted);
  border-radius: 0 6px 6px 0;
}
.notice-format :deep(.ProseMirror img) {
  max-width: 100%;
  height: auto;
  border-radius: 8px;
  border: 1px solid var(--weak-border);
  margin: 8px 0;
}
</style>
