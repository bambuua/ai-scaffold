/** 数据库页码分页协议。 */
export interface Page<T> {
  items: T[]
  total: number
  pageNum: number
  pageSize: number
}
