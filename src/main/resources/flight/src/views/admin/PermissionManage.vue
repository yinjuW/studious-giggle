<template>
  <div class="permission-page">
    <div class="page-header">
      <h2 class="page-title">
        <el-icon><Key /></el-icon>
        权限配置
      </h2>
      <el-button type="primary" @click="savePermissions">
        <el-icon><Check /></el-icon>
        保存权限
      </el-button>
    </div>

    <p class="page-hint">
      为各角色勾选可访问的模块后，点击「保存权限」生效；保存成功后左侧菜单将按当前登录角色展示对应入口。
    </p>

    <el-card>
      <el-table :data="permissionRows" border v-loading="loading">
        <el-table-column prop="moduleName" label="模块名称" min-width="220" />
        <el-table-column label="超级管理员" width="180" align="center">
          <template #default="{ row }">
            <el-checkbox v-model="row.superAdmin" />
          </template>
        </el-table-column>
        <el-table-column label="运营管理员" width="180" align="center">
          <template #default="{ row }">
            <el-checkbox v-model="row.operator" />
          </template>
        </el-table-column>
        <el-table-column label="只读管理员" width="180" align="center">
          <template #default="{ row }">
            <el-checkbox v-model="row.viewer" />
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminApi } from '@/api'

const loading = ref(false)
const permissionRows = ref([])

async function loadPermissions() {
  loading.value = true
  try {
    const res = await adminApi.getPermissions()
    permissionRows.value = Array.isArray(res.data) ? res.data : []
  } catch (error) {
    console.error('加载权限配置失败:', error)
    ElMessage.error(error.message || '加载权限配置失败')
  } finally {
    loading.value = false
  }
}

async function savePermissions() {
  try {
    await ElMessageBox.confirm(
      '保存后将立即影响各管理员角色的菜单与接口访问范围，请确认矩阵无误后再提交。',
      '保存权限矩阵',
      { type: 'warning', confirmButtonText: '确认保存', cancelButtonText: '取消' }
    )
    await adminApi.savePermissions(permissionRows.value)
    ElMessage.success('权限配置已保存')
  } catch (error) {
    if (error !== 'cancel') {
      console.error('保存权限配置失败:', error)
      ElMessage.error(error.message || '保存权限配置失败')
    }
  }
}

onMounted(() => {
  loadPermissions()
})
</script>

<style scoped>
.permission-page {
  min-width: 920px;
}

.page-header {
  margin-bottom: 16px;
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.page-title {
  margin: 0;
  font-size: 20px;
  font-weight: 700;
  display: flex;
  align-items: center;
  gap: 8px;
}

.page-hint {
  margin: 0 0 16px;
  font-size: 13px;
  line-height: 1.5;
  color: var(--el-text-color-secondary);
}
</style>
