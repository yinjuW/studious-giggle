<template>
  <footer class="site-footer" role="contentinfo">
    <div class="footer-inner">
      <div class="footer-col">
        <div class="footer-brand">CA 机票预订系统</div>
        <p class="footer-slogan">安全 · 便捷 · 一站式出行服务</p>
      </div>
      <div class="footer-col">
        <div class="footer-heading">快捷服务</div>
        <a class="footer-link" href="javascript:void(0)" @click.prevent="go('/travel-tips')">联系我们</a>
        <a class="footer-link" href="javascript:void(0)" @click.prevent="go('/travel-tips')">关于我们</a>
        <a class="footer-link" href="javascript:void(0)" @click.prevent="go('/travel-tips')">隐私政策</a>
        <a class="footer-link" href="javascript:void(0)" @click.prevent="go('/travel-tips')">用户协议</a>
      </div>
      <div class="footer-col">
        <div class="footer-heading">出行指南</div>
        <a class="footer-link" href="javascript:void(0)" @click.prevent="go('/checkin')">值机指南</a>
        <a class="footer-link" href="javascript:void(0)" @click.prevent="go('/travel-tips')">行李规定</a>
        <a class="footer-link" href="javascript:void(0)" @click.prevent="go('/refund-change')">退票规则</a>
        <a class="footer-link" href="javascript:void(0)" @click.prevent="go('/travel-tips')">安检须知</a>
      </div>
      <div class="footer-col">
        <div class="footer-heading">客服信息</div>
        <p class="footer-line">客服电话：95583（示例）</p>
        <p class="footer-line">服务时间：每日 08:00 - 22:00</p>
        <a class="footer-link" href="javascript:void(0)" @click.prevent="go('/travel-tips')">在线客服</a>
        <p class="footer-muted footer-icp">
          <a
            class="footer-icp-link"
            href="https://beian.miit.gov.cn/"
            target="_blank"
            rel="noreferrer"
          >京ICP备00000000号-1（示例）</a>
        </p>
      </div>
    </div>
  </footer>
</template>

<script setup>
import { useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { useOrderStore } from '@/stores/order'
import { navigateToCheckin } from '@/utils/checkinEntry'
import { routerPushSafe } from '@/utils/safeRouter'

const router = useRouter()
const userStore = useUserStore()
const orderStore = useOrderStore()

async function go(path) {
  if (path === '/checkin') {
    if (!userStore.isLoggedIn) {
      await routerPushSafe(router, { path: '/login', query: { redirect: '/checkin' } })
      return
    }
    await navigateToCheckin(router, orderStore, [], { showEmptyHint: false })
    return
  }
  await routerPushSafe(router, path)
}
</script>

<style scoped>
.site-footer {
  margin-top: 32px;
  background: #1f2937;
  color: #e5e7eb;
  padding: 36px 16px 28px;
}
.footer-inner {
  max-width: 1200px;
  margin: 0 auto;
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 24px;
}
.footer-brand {
  font-weight: 800;
  font-size: 16px;
  color: #fff;
  margin-bottom: 8px;
}
.footer-slogan {
  margin: 0 0 8px;
  font-size: 13px;
  color: #d1d5db;
}
.footer-heading {
  font-weight: 700;
  color: #fff;
  margin-bottom: 10px;
  font-size: 14px;
}
.footer-link {
  display: block;
  color: #d1d5db;
  text-decoration: none;
  font-size: 13px;
  padding: 4px 0;
  cursor: pointer;
  transition: color 0.2s ease;
}
.footer-link:hover {
  color: #fca5a5;
}
.footer-line {
  margin: 0 0 6px;
  font-size: 13px;
  color: #d1d5db;
}
.footer-muted {
  margin: 8px 0 0;
  font-size: 12px;
  color: #9ca3af;
}
.footer-icp-link {
  color: #9ca3af;
  text-decoration: none;
}
.footer-icp-link:hover {
  color: #fca5a5;
}
@media (max-width: 900px) {
  .footer-inner {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
@media (max-width: 520px) {
  .footer-inner {
    grid-template-columns: 1fr;
  }
}
</style>
