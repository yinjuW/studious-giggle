/**
 * 当后台 NOTICE 板块无已发布数据时，首页跑马灯与「航司公告」列表共用此兜底文案。
 * id 为 null 表示非库内公告，仅展示、不可进详情页。
 */
export const NOTICE_FALLBACK_ROWS = [
  { id: null, title: '国内航班建议起飞前2小时到达机场办理手续', createTime: '' },
  { id: null, title: '值机开放时间为起飞前24小时至2小时', createTime: '' },
  { id: null, title: '退改签可在“服务办理-退改签服务”提交申请', createTime: '' }
]
