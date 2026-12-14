export const SPECIAL_SERVICE_TYPES = [
  {
    value: 'PREGNANCY_CARE',
    label: '孕妇关怀服务',
    intro: '为孕期旅客提供优先登机、地面引导等协助服务。',
    deadlineHours: 24,
    requiredMaterial: false,
    materialHint: '建议上传孕检证明，系统会校验旅客性别'
  },
  {
    value: 'UNACCOMPANIED_MINOR',
    label: '无成人陪伴儿童',
    intro: '5-12 周岁必须申请，12-18 周岁可自愿申请。',
    deadlineHours: 24,
    deadlineCutoff: '16:00',
    requiredMaterial: false,
    materialHint: '可选上传出生证明或监护信息材料'
  },
  {
    value: 'BABY_BASSINET',
    label: '婴儿摇篮服务',
    intro: '携带未满 1 周岁婴儿旅客可申请（宽体机优先）。',
    deadlineHours: 24,
    requiredMaterial: false,
    materialHint: '建议上传婴儿年龄相关证明'
  },
  {
    value: 'WHEELCHAIR_GROUND',
    label: '地面轮椅服务',
    intro: '行动不便、患病或残障旅客可申请。',
    deadlineHours: 24,
    requiredMaterial: false,
    materialHint: '可选上传病历或辅助说明'
  },
  {
    value: 'WHEELCHAIR_CHECKED_ELECTRIC',
    label: '托运电动轮椅服务',
    intro: '下肢残疾旅客可申请，需提供轮椅规格说明。',
    deadlineHours: 48,
    requiredMaterial: true,
    materialHint: '必须上传轮椅规格参数或电池说明'
  },
  {
    value: 'HEARING_IMPAIRED',
    label: '听觉障碍旅客服务',
    intro: '听力障碍旅客可申请地面协助。',
    deadlineHours: 24,
    requiredMaterial: false,
    materialHint: '可选上传相关证明'
  },
  {
    value: 'VISUAL_IMPAIRED',
    label: '视觉障碍旅客服务',
    intro: '视力障碍旅客可申请，建议填写陪同人信息。',
    deadlineHours: 24,
    requiredMaterial: true,
    materialHint: '建议上传残障证明并在需求中填写陪同人信息'
  },
  {
    value: 'PET_TRANSPORT',
    label: '小动物运输服务',
    intro: '携带宠物旅客可申请托运小动物服务。',
    deadlineHours: 72,
    requiredMaterial: true,
    materialHint: '必须上传动物检疫证明'
  }
]

export const SPECIAL_STATUS_META = {
  PENDING: { label: '待审核', tagType: 'info' },
  APPROVED: { label: '已通过', tagType: 'success' },
  REJECTED: { label: '已拒绝', tagType: 'danger' },
  CANCELLED: { label: '已取消', tagType: '' }
}
