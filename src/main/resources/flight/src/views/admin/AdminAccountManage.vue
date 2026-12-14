<template>
  <div class="admin-account-page">
    <div class="page-header">
      <h2 class="page-title">
        <el-icon><Avatar /></el-icon>
        管理员/角色管理
      </h2>
      <el-button type="primary" @click="openCreateDialog">
        <el-icon><Plus /></el-icon>
        新增管理员
      </el-button>
    </div>

    <el-alert
      class="role-tip"
      :closable="false"
      type="info"
      show-icon
      title="仅超级管理员可进行管理员账号与角色分配操作；普通运营账号仅可查看业务模块。"
    />

    <el-card class="filter-card">
      <el-form inline>
        <el-form-item label="管理员账号">
          <el-input v-model="keyword" placeholder="请输入用户名" clearable style="width: 200px" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="loadAdmins">查询</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card>
      <el-table :data="adminList" stripe v-loading="loading">
        <el-table-column prop="id" label="ID" width="90" />
        <el-table-column prop="username" label="用户名" min-width="180" />
        <el-table-column prop="adminRole" label="后台角色" width="120">
          <template #default="{ row }">
            {{ adminRoleLabel(row) }}
          </template>
        </el-table-column>
        <el-table-column prop="phone" label="手机号" width="160" />
        <el-table-column prop="email" label="邮箱" min-width="220" />
        <el-table-column prop="enabled" label="状态" width="120">
          <template #default="{ row }">
            <el-switch :model-value="row.enabled !== false" @change="(v) => toggleEnabled(row, v)" />
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="180" />
        <el-table-column label="操作" width="220">
          <template #default="{ row }">
            <el-button type="primary" link @click="editRow(row)">编辑</el-button>
            <el-button type="warning" link @click="resetPassword(row)">重置密码</el-button>
            <el-button type="danger" link @click="removeRow(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑管理员' : '新增管理员'" width="520px">
      <el-form :model="formData" label-width="90px">
        <el-form-item label="用户名">
          <el-input v-model="formData.username" :disabled="!!editingId" />
        </el-form-item>
        <el-form-item v-if="!editingId" label="密码">
          <el-input v-model="formData.password" type="password" show-password />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="formData.phone" />
        </el-form-item>
        <el-form-item label="邮箱">
          <el-input v-model="formData.email" />
        </el-form-item>
        <el-form-item v-if="!isBuiltInSuperAdmin" label="后台角色">
          <el-select v-model="formData.adminRole" placeholder="请选择" style="width: 100%">
            <el-option label="运营管理（OPERATOR）" value="OPERATOR" />
            <el-option label="只读运营（VIEWER）" value="VIEWER" />
          </el-select>
        </el-form-item>
        <el-form-item v-else label="后台角色">
          <el-input model-value="超级管理员（内置账号）" disabled />
        </el-form-item>
        <el-form-item label="状态">
          <el-switch v-model="formData.enabled" active-text="启用" inactive-text="禁用" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="saveAdmin">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminApi } from '@/api'
import { parsePositiveIntId } from '@/utils/parseIds'

const loading = ref(false)
const keyword = ref('')
const adminList = ref([])
const dialogVisible = ref(false)
const editingId = ref(null)

const formData = reactive({
  username: '',
  password: '',
  phone: '',
  email: '',
  adminRole: 'OPERATOR',
  enabled: true
})

const isBuiltInSuperAdmin = computed(
  () => editingId.value && String(formData.username || '').toLowerCase() === 'admin'
)

function adminRoleLabel(row) {
  const r = row?.adminRole
  if (r === 'SUPER_ADMIN') return '超级管理员'
  if (r === 'VIEWER') return '只读运营'
  if (r === 'OPERATOR') return '运营管理'
  return r || '—'
}

async function loadAdmins() {
  loading.value = true
  try {
    const res = await adminApi.getUsers({ role: 'ADMIN', username: keyword.value, page: 1, size: 100 })
    const list = Array.isArray(res.data) ? res.data : (res.data?.list || [])
    adminList.value = list.filter(item => item.role === 'ADMIN')
  } catch (error) {
    console.error('加载管理员失败:', error)
    adminList.value = [
      { id: 1, username: 'admin', phone: '13800138000', email: 'admin@example.com', enabled: true, createTime: '2026-01-01 10:00:00', role: 'ADMIN' }
    ]
  } finally {
    loading.value = false
  }
}

function resetForm() {
  Object.assign(formData, {
    username: '',
    password: '',
    phone: '',
    email: '',
    adminRole: 'OPERATOR',
    enabled: true
  })
}

function openCreateDialog() {
  editingId.value = null
  resetForm()
  dialogVisible.value = true
}

function editRow(row) {
  editingId.value = row.id
  Object.assign(formData, {
    username: row.username || '',
    password: '',
    phone: row.phone || '',
    email: row.email || '',
    adminRole:
      String(row.username || '').toLowerCase() === 'admin'
        ? 'SUPER_ADMIN'
        : row.adminRole === 'VIEWER'
          ? 'VIEWER'
          : 'OPERATOR',
    enabled: row.enabled !== false
  })
  dialogVisible.value = true
}

async function saveAdmin() {
  if (!formData.username.trim()) {
    ElMessage.warning('请输入用户名')
    return
  }
  if (!editingId.value && !formData.password.trim()) {
    ElMessage.warning('请输入初始密码')
    return
  }

  try {
    if (editingId.value) {
      const uid = parsePositiveIntId(editingId.value)
      if (uid == null) {
        ElMessage.error('用户ID无效')
        return
      }
      const updateBody = {
        phone: formData.phone,
        email: formData.email,
        enabled: formData.enabled,
        role: 'ADMIN'
      }
      if (!isBuiltInSuperAdmin.value) {
        updateBody.adminRole = formData.adminRole
      }
      await adminApi.updateUser(uid, updateBody)
      ElMessage.success('管理员信息已更新')
    } else {
      await adminApi.createUser({
        username: formData.username,
        password: formData.password,
        phone: formData.phone,
        email: formData.email,
        role: 'ADMIN',
        adminRole: formData.adminRole,
        enabled: formData.enabled
      })
      ElMessage.success('管理员已创建')
    }
    dialogVisible.value = false
    loadAdmins()
  } catch (error) {
    console.error('保存管理员失败:', error)
    ElMessage.error(error.message || '保存失败')
  }
}

async function resetPassword(row) {
  const uid = parsePositiveIntId(row.id)
  if (uid == null) {
    ElMessage.error('用户ID无效')
    return
  }
  try {
    await ElMessageBox.confirm(`确定重置管理员 ${row.username} 的密码吗？`, '提示', { type: 'warning' })
    await adminApi.resetPassword(uid)
    ElMessage.success('密码已重置为默认值')
  } catch (error) {
    if (error !== 'cancel') ElMessage.error('重置失败')
  }
}

async function toggleEnabled(row, value) {
  const uid = parsePositiveIntId(row.id)
  if (uid == null) {
    ElMessage.error('用户ID无效')
    return
  }
  try {
    await adminApi.toggleUserStatus(uid, value)
    ElMessage.success(value ? '已启用' : '已禁用')
    await loadAdmins()
  } catch (error) {
    ElMessage.error(error.message || '状态更新失败')
  }
}

async function removeRow(row) {
  const uid = parsePositiveIntId(row.id)
  if (uid == null) {
    ElMessage.error('用户ID无效')
    return
  }
  try {
    await ElMessageBox.confirm(`确定删除管理员 ${row.username} 吗？`, '删除确认', { type: 'warning' })
    await adminApi.deleteUser(uid)
    ElMessage.success('删除成功')
    loadAdmins()
  } catch (error) {
    if (error !== 'cancel') ElMessage.error(error.message || '删除失败')
  }
}

onMounted(() => {
  loadAdmins()
})
</script>

<style scoped>
.admin-account-page {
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

.filter-card {
  margin-bottom: 16px;
}

.role-tip {
  margin-bottom: 16px;
}
</style>
