const limit = 5 * 1024 * 1024

/** SVG 仅作为浏览器图片解码，不插入文档；上传的是静态 PNG。 */
export async function prepareNoticeImage(file: File): Promise<File> {
  if (file.size > limit) throw new Error('单张图片不能超过 5 MiB')
  if (file.type === 'image/png' || file.type === 'image/jpeg') return file
  if (file.type !== 'image/svg+xml' && !/\.svg$/i.test(file.name))
    throw new Error('请选择 PNG、JPEG 或 SVG 图片')
  const url = window.URL.createObjectURL(new window.Blob([file], { type: 'image/svg+xml' }))
  try {
    const image = new window.Image()
    image.src = url
    await image.decode()
    const scale = Math.min(1, 2048 / Math.max(image.naturalWidth, image.naturalHeight))
    if (!image.naturalWidth || !image.naturalHeight) throw new Error('SVG 没有可显示的尺寸')
    const canvas = document.createElement('canvas')
    canvas.width = Math.max(1, Math.round(image.naturalWidth * scale))
    canvas.height = Math.max(1, Math.round(image.naturalHeight * scale))
    const context = canvas.getContext('2d')
    if (!context) throw new Error('当前浏览器无法生成 SVG 预览')
    context.drawImage(image, 0, 0, canvas.width, canvas.height)
    const png = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, 'image/png'))
    if (!png || png.size > limit) throw new Error('SVG 转换后的图片超过 5 MiB')
    return new window.File([png], file.name.replace(/\.svg$/i, '') + '.png', { type: 'image/png' })
  } finally {
    window.URL.revokeObjectURL(url)
  }
}

/** Base64 仅作为输入，落库前转为普通上传文件。 */
export async function decodeNoticeImage(value: string) {
  if (value.length > 7_000_000) throw new Error('单张图片不能超过 5 MiB')
  const matched = /^data:image\/(png|jpeg|svg\+xml);base64,[a-z0-9+/=]+$/i.exec(value)
  if (!matched) throw new Error('请输入 PNG、JPEG 或 SVG 的 Base64 图片地址')
  const blob = await (await window.fetch(value)).blob()
  return new window.File(
    [blob],
    matched[1] === 'svg+xml' ? '粘贴图片.svg' : '粘贴图片.' + matched[1],
    { type: blob.type },
  )
}
