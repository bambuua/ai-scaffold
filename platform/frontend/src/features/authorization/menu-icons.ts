import type { Component } from 'vue'
import {
  Avatar,
  Bell,
  Box,
  Calendar,
  ChatDotRound,
  Coin,
  Collection,
  Compass,
  Connection,
  Cpu,
  DataAnalysis,
  Document,
  Files,
  Folder,
  FolderOpened,
  Grid,
  Histogram,
  House,
  Key,
  Link,
  Lock,
  MagicStick,
  Management,
  Memo,
  Menu,
  Message,
  Monitor,
  Notebook,
  Odometer,
  OfficeBuilding,
  Operation,
  PieChart,
  Promotion,
  Setting,
  Tickets,
  Tools,
  User,
  UserFilled,
  View,
  Warning,
} from '@element-plus/icons-vue'

export interface MenuIconOption {
  key: string
  label: string
  group: string
  component: Component
}

export const menuIconOptions: MenuIconOption[] = [
  // 导航与工作台
  { key: 'House', label: '首页概览', group: '导航与工作台', component: House },
  { key: 'Odometer', label: '仪表盘', group: '导航与工作台', component: Odometer },
  { key: 'Grid', label: '工作台', group: '导航与工作台', component: Grid },
  { key: 'Menu', label: '菜单目录', group: '导航与工作台', component: Menu },
  { key: 'Compass', label: '探索导航', group: '导航与工作台', component: Compass },
  // 组织与成员
  { key: 'OfficeBuilding', label: '机构组织', group: '组织与成员', component: OfficeBuilding },
  { key: 'Management', label: '组织架构', group: '组织与成员', component: Management },
  { key: 'User', label: '用户档案', group: '组织与成员', component: User },
  { key: 'UserFilled', label: '成员管理', group: '组织与成员', component: UserFilled },
  { key: 'Avatar', label: '身份账户', group: '组织与成员', component: Avatar },
  // 安全与权限
  { key: 'Lock', label: '安全锁定', group: '安全与权限', component: Lock },
  { key: 'Key', label: '权限密钥', group: '安全与权限', component: Key },
  { key: 'Monitor', label: '在线监控', group: '安全与权限', component: Monitor },
  { key: 'View', label: '审计核验', group: '安全与权限', component: View },
  { key: 'Warning', label: '风险告警', group: '安全与权限', component: Warning },
  // AI 与研发工程
  { key: 'Cpu', label: 'AI 引擎', group: 'AI 与研发工程', component: Cpu },
  { key: 'MagicStick', label: '智能助手', group: 'AI 与研发工程', component: MagicStick },
  { key: 'Connection', label: '接口拓扑', group: 'AI 与研发工程', component: Connection },
  { key: 'Operation', label: '流程编排', group: 'AI 与研发工程', component: Operation },
  { key: 'Box', label: '模型仓库', group: 'AI 与研发工程', component: Box },
  { key: 'Coin', label: '数据源', group: 'AI 与研发工程', component: Coin },
  { key: 'Promotion', label: '发布分发', group: 'AI 与研发工程', component: Promotion },
  // 数据与分析
  { key: 'DataAnalysis', label: '数据分析', group: '数据与分析', component: DataAnalysis },
  { key: 'Histogram', label: '统计报表', group: '数据与分析', component: Histogram },
  { key: 'PieChart', label: '占比分布', group: '数据与分析', component: PieChart },
  // 文档与文件
  { key: 'Folder', label: '目录文件夹', group: '文档与文件', component: Folder },
  { key: 'FolderOpened', label: '展开目录', group: '文档与文件', component: FolderOpened },
  { key: 'Document', label: '文档页面', group: '文档与文件', component: Document },
  { key: 'Files', label: '文件存储', group: '文档与文件', component: Files },
  { key: 'Collection', label: '数据字典', group: '文档与文件', component: Collection },
  { key: 'Notebook', label: '操作日志', group: '文档与文件', component: Notebook },
  { key: 'Tickets', label: '工单审批', group: '文档与文件', component: Tickets },
  { key: 'Memo', label: '审阅记录', group: '文档与文件', component: Memo },
  // 通知与系统
  { key: 'Bell', label: '站内通知', group: '通知与系统', component: Bell },
  { key: 'Message', label: '消息中心', group: '通知与系统', component: Message },
  { key: 'ChatDotRound', label: '对话协作', group: '通知与系统', component: ChatDotRound },
  { key: 'Setting', label: '系统设置', group: '通知与系统', component: Setting },
  { key: 'Tools', label: '运维工具', group: '通知与系统', component: Tools },
  { key: 'Calendar', label: '日程排程', group: '通知与系统', component: Calendar },
  { key: 'Link', label: '外部链接', group: '通知与系统', component: Link },
]

export const menuIconMap: Record<string, Component> = Object.fromEntries(
  menuIconOptions.map((item) => [item.key, item.component]),
)

export const menuIconGroups: { label: string; options: MenuIconOption[] }[] = [
  '导航与工作台',
  '组织与成员',
  '安全与权限',
  'AI 与研发工程',
  '数据与分析',
  '文档与文件',
  '通知与系统',
].map((group) => ({
  label: group,
  options: menuIconOptions.filter((item) => item.group === group),
}))
