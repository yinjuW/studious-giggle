<template>
  <div class="sp-home">
    <section class="hero">
      <div class="hero-inner">
        <h1>特殊旅客出行服务</h1>
        <p>全程贴心陪伴，安心无忧出行</p>
        <el-button type="danger" size="large" @click="goApply()">立即申请</el-button>
      </div>
    </section>

    <el-card class="block">
      <template #header>
        <div class="block-title">服务类型</div>
      </template>
      <div class="card-grid">
        <div v-for="item in services" :key="item.value" class="service-card">
          <div class="service-name">{{ item.label }}</div>
          <div class="service-intro">{{ item.intro }}</div>
          <div class="service-meta">申请时限：起飞前 {{ item.deadlineHours }} 小时</div>
          <el-button type="danger" plain @click="goApply(item.value)">立即办理</el-button>
        </div>
      </div>
    </el-card>

    <el-card class="block">
      <template #header>
        <div class="block-title">办理须知</div>
      </template>
      <el-collapse>
        <el-collapse-item title="申请准入规则">
          <ul class="rule-list">
            <li>仅支持已支付、未值机、未取消的本人机票订单提交申请。</li>
            <li>同一订单可提交多项服务申请，但同一服务类型仅可提交 1 次。</li>
            <li>服务申请提交后默认状态为待审核，仅待审核申请可编辑或取消。</li>
          </ul>
        </el-collapse-item>
        <el-collapse-item title="材料与时限规则">
          <ul class="rule-list">
            <li>轮椅托运、视觉障碍、小动物运输等服务需上传证明材料。</li>
            <li>提交前请确认申请时限，超时将无法提交。</li>
            <li>无成人陪伴儿童服务建议于起飞前 1 天 16:00 前办理。</li>
          </ul>
        </el-collapse-item>
        <el-collapse-item title="乘机注意事项">
          <ul class="rule-list">
            <li>审核通过后请保留申请单号，值机时配合现场核验。</li>
            <li>如遇航班变动，请及时在“我的特殊旅客服务”中查看申请状态。</li>
            <li>特殊旅客服务以航司现场保障能力与安全规范为准。</li>
          </ul>
        </el-collapse-item>
      </el-collapse>
    </el-card>

    <el-card class="block">
      <template #header>
        <div class="block-title">常见问题</div>
      </template>
      <el-collapse>
        <el-collapse-item title="提交后多久可以看到审核结果？">
          <p class="faq-text">通常会在管理员审核后更新状态，你可以在“我的特殊旅客服务”中实时查看。</p>
        </el-collapse-item>
        <el-collapse-item title="已提交申请还能修改吗？">
          <p class="faq-text">仅待审核状态支持编辑；已通过、已拒绝和已取消状态仅支持查看详情。</p>
        </el-collapse-item>
        <el-collapse-item title="为什么有些订单无法申请？">
          <p class="faq-text">仅符合准入规则的订单可申请，比如必须已支付且未值机。</p>
        </el-collapse-item>
      </el-collapse>
    </el-card>
  </div>
</template>

<script setup>
import { useRouter } from 'vue-router'
import { SPECIAL_SERVICE_TYPES } from '@/constants/special-passenger'
import { routerPushSafe } from '@/utils/safeRouter'

const router = useRouter()
const services = SPECIAL_SERVICE_TYPES

function goApply(serviceType) {
  if (!serviceType) {
    void routerPushSafe(router, '/special-passenger/apply')
    return
  }
  void routerPushSafe(router, `/special-passenger/apply?serviceType=${encodeURIComponent(serviceType)}`)
}
</script>

<style scoped>
.sp-home { max-width: 1100px; }
.hero {
  border-radius: 12px;
  background: linear-gradient(120deg, #e31837 0%, #b30f2a 100%);
  color: #fff;
  padding: 34px 36px;
  margin-bottom: 16px;
}
.hero-inner h1 { margin: 0; font-size: 30px; font-weight: 700; }
.hero-inner p { margin: 10px 0 20px; opacity: 0.95; }
.block { margin-bottom: 16px; }
.block-title { font-weight: 700; font-size: 16px; }
.card-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}
.service-card {
  border: 1px solid #f1f5f9;
  border-radius: 10px;
  padding: 14px;
  transition: all 0.2s ease;
}
.service-card:hover {
  border-color: #fecdd3;
  box-shadow: 0 8px 18px rgba(227, 24, 55, 0.08);
}
.service-name { font-size: 16px; font-weight: 700; color: #111827; }
.service-intro { color: #4b5563; line-height: 1.7; margin-top: 6px; min-height: 52px; }
.service-meta { color: #e31837; font-size: 13px; margin: 10px 0 12px; }
.rule-list { margin: 0; padding-left: 18px; color: #4b5563; line-height: 1.9; }
.faq-text { margin: 0; color: #4b5563; line-height: 1.8; }
</style>
