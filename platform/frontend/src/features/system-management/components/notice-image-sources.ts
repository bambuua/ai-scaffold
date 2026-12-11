/** 只为后端清洗后的平台图片占位符补上当前阅读场景的授权地址。 */
export function noticeImageSources(html: string, source?: (id: string) => string) {
  const template = document.createElement('template')
  template.innerHTML = html
  template.content.querySelectorAll('img').forEach((image) => {
    const id = image.getAttribute('data-file-id')
    if (id && source) image.src = source(id)
    if (id && !source) image.removeAttribute('src')
    image.referrerPolicy = 'no-referrer'
  })
  return template.innerHTML
}
