<template>
  <div class="page-card">
    <h2 class="title">出行须知</h2>
    <div class="tip-grid">
      <section class="tip-item">
        <h3>行李规定</h3>
        <p>经济舱建议随身 1 件（不超过 5kg），托运行李以购票规则为准，值机前请确认舱位权益。</p>
      </section>
      <section class="tip-item">
        <h3>乘机流程</h3>
        <p>建议起飞前 2 小时到达机场，先办理值机与行李托运，再通过安检前往登机口。</p>
      </section>
      <section class="tip-item">
        <h3>特殊旅客服务</h3>
        <p>老幼病残孕旅客可在购票后联系航司申请协助，建议至少提前 24 小时提交需求。</p>
      </section>
      <section class="tip-item">
        <h3>证件与实名</h3>
        <p>请确保证件信息与乘客信息一致，值机与登机均需出示有效身份证件。</p>
      </section>
    </div>
  </div>
</template>

<style scoped>
.page-card { background: #fff; border-radius: 10px; padding: 20px; box-shadow: 0 2px 12px rgba(0,0,0,.05); }
.title { margin: 0 0 16px; }
.tip-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
.tip-item { border: 1px solid #f0f0f0; border-radius: 8px; padding: 12px; background: #fafafa; }
.tip-item h3 { margin: 0 0 6px; color: #e31837; font-size: 15px; }
.tip-item p { margin: 0; color: #374151; line-height: 1.7; }
</style>
