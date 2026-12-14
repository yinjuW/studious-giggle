<template>
  <div class="flight-manage-page">
    <div class="page-header">
      <h2 class="page-title">
        <el-icon><User /></el-icon>
        用户管理
      </h2>
      <div class="header-actions">
        <el-button @click="handleExport">
          <el-icon><Download /></el-icon>
          导出 Excel
        </el-button>
        <el-button type="primary" @click="openCreateDialog">
          <el-icon><Plus /></el-icon>
          新增用户
        </el-button>
      </div>
    </div>

    <!-- 搜索筛选 -->
    <el-card class="filter-card">
      <el-alert
        v-if="fromDashDateHint"
        class="dash-hint"
        type="info"
        :closable="false"
        show-icon
        :title="fromDashDateHint"
      />
      <el-form :model="searchForm" inline>
        <el-form-item label="用户名">
          <el-input v-model="searchForm.username" placeholder="请输入用户名" clearable style="width: 150px" />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="searchForm.phone" placeholder="请输入手机号" clearable style="width: 150px" />
        </el-form-item>
        <el-form-item label="角色">
          <el-select v-model="searchForm.role" placeholder="全部" clearable style="width: 120px">
            <el-option label="普通用户" value="USER" />
            <el-option label="管理员" value="ADMIN" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="searchForm.enabled" placeholder="全部" clearable style="width: 100px">
            <el-option label="启用" :value="true" />
            <el-option label="禁用" :value="false" />
          </el-select>
        </el-form-item>
        <el-form-item label="注册日期">
          <el-date-picker
            v-model="registerDateRange"
            type="daterange"
            range-separator="至"
            start-placeholder="开始"
            end-placeholder="结束"
            value-format="YYYY-MM-DD"
            clearable
            style="width: 260px"
            @change="onRegisterDateChange"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="handleSearch">
            <el-icon><Search /></el-icon>
            搜索
          </el-button>
          <el-button @click="resetSearch">
            <el-icon><Refresh /></el-icon>
            重置
          </el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <!-- 用户列表 -->
    <el-card class="table-card">
      <el-table :data="userList" stripe v-loading="loading" row-key="id">
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="username" label="用户名" width="120">
          <template #default="{ row }">
            <div class="user-info">
              <el-avatar :size="32" class="user-avatar">
                {{ row.username?.charAt(0)?.toUpperCase() || 'U' }}
              </el-avatar>
              <span>{{ row.username }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="realName" label="真实姓名" width="100">
          <template #default="{ row }">
            {{ row.realName || '-' }}
          </template>
        </el-table-column>
        <el-table-column prop="phone" label="手机号" width="130">
          <template #default="{ row }">
            {{ row.phone || '-' }}
          </template>
        </el-table-column>
        <el-table-column prop="email" label="邮箱" min-width="180">
          <template #default="{ row }">
            {{ row.email || '-' }}
          </template>
        </el-table-column>
        <el-table-column prop="gender" label="性别" width="80">
          <template #default="{ row }">
            {{ genderText(row.gender) }}
          </template>
        </el-table-column>
        <el-table-column prop="role" label="角色" width="100">
          <template #default="{ row }">
            <el-tag :type="row.role === 'ADMIN' ? 'danger' : 'primary'">
              {{ row.role === 'ADMIN' ? '管理员' : '普通用户' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="adminRole" label="后台角色" width="110">
          <template #default="{ row }">
            {{ row.role === 'ADMIN' ? adminRoleLabel(row) : '—' }}
          </template>
        </el-table-column>
        <el-table-column prop="enabled" label="状态" width="80">
          <template #default="{ row }">
            <el-switch
              :model-value="row.enabled !== false"
              :before-change="() => handleToggleBefore(row)"
              :loading="row.toggling"
            />
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="注册时间" width="160" />
        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <el-button type="primary" link size="small" @click="openEditDialog(row)">
              <el-icon><Edit /></el-icon>
              编辑
            </el-button>
            <el-button type="warning" link size="small" @click="handleResetPassword(row)">
              <el-icon><Key /></el-icon>
              重置密码
            </el-button>
            <el-button type="danger" link size="small" @click="handleDelete(row)">
              <el-icon><Delete /></el-icon>
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination-wrapper">
        <el-pagination
          v-model:current-page="pagination.page"
          v-model:page-size="pagination.size"
          :page-sizes="[10, 20, 50, 100, 200]"
          :total="pagination.total"
          layout="total, sizes, prev, pager, next, jumper"
          @size-change="handleSizeChange"
          @current-change="handlePageChange"
        />
      </div>
    </el-card>

    <!-- 新增/编辑用户弹窗 -->
    <el-dialog
      v-model="dialogVisible"
      :title="isEdit ? '编辑用户' : '新增用户'"
      width="500px"
      :close-on-click-modal="false"
    >
      <el-form 
        ref="formRef" 
        :model="formData" 
        :rules="formRules" 
        label-width="90px"
      >
        <el-form-item label="用户名" prop="username">
          <el-input v-model="formData.username" placeholder="请输入用户名" :disabled="isEdit" />
        </el-form-item>

        <el-form-item v-if="!isEdit" label="密码" prop="password">
          <el-input v-model="formData.password" type="password" placeholder="请输入密码" show-password />
        </el-form-item>

        <el-form-item label="真实姓名" prop="realName">
          <el-input v-model="formData.realName" placeholder="请输入真实姓名" />
        </el-form-item>

        <el-form-item label="手机号" prop="phone">
          <el-input v-model="formData.phone" placeholder="请输入手机号" />
        </el-form-item>

        <el-form-item label="邮箱" prop="email">
          <el-input v-model="formData.email" placeholder="请输入邮箱" />
        </el-form-item>

        <el-form-item label="性别" prop="gender">
          <el-radio-group v-model="formData.gender">
            <el-radio :label="1">男</el-radio>
            <el-radio :label="2">女</el-radio>
            <el-radio :label="0">保密</el-radio>
          </el-radio-group>
        </el-form-item>

        <el-form-item label="角色" prop="role">
          <el-select v-model="formData.role" style="width: 100%">
            <el-option label="普通用户" value="USER" />
            <el-option label="管理员" value="ADMIN" />
          </el-select>
        </el-form-item>

        <el-form-item v-if="formData.role === 'ADMIN'" label="后台角色">
          <template v-if="String(formData.username || '').toLowerCase() === 'admin' && isEdit">
            <el-input model-value="超级管理员（内置账号）" disabled />
          </template>
          <el-select v-else v-model="formData.adminRole" style="width: 100%">
            <el-option label="运营管理（OPERATOR）" value="OPERATOR" />
            <el-option label="只读运营（VIEWER）" value="VIEWER" />
          </el-select>
        </el-form-item>

        <el-form-item label="状态">
          <el-switch v-model="formData.enabled" active-text="启用" inactive-text="禁用" />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="handleSubmit" :loading="submitting">
          {{ isEdit ? '保存修改' : '创建用户' }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { useRoute, onBeforeRouteUpdate } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminApi } from '@/api'
import { parseAdminPagedPayload } from '@/utils/adminPagedPayload'
import { adminListPageSize, parsePositiveIntId } from '@/utils/parseIds'

const route = useRoute()

const loading = ref(false)
const submitting = ref(false)
const dialogVisible = ref(false)
const isEdit = ref(false)
const formRef = ref(null)

const searchForm = reactive({
  username: '',
  phone: '',
  role: '',
  enabled: '',
  createDateStart: '',
  createDateEnd: ''
})
const registerDateRange = ref([])

const fromDashDateHint = computed(() => {
  if (searchForm.createDateStart && searchForm.createDateEnd) {
    return `当前按注册日期筛选：${searchForm.createDateStart} ～ ${searchForm.createDateEnd}（可由控制台「今日新增用户」跳转带入）`
  }
  return ''
})

function onRegisterDateChange(val) {
  if (Array.isArray(val) && val.length === 2) {
    searchForm.createDateStart = val[0]
    searchForm.createDateEnd = val[1]
  } else {
    searchForm.createDateStart = ''
    searchForm.createDateEnd = ''
  }
}

function applyQueryFromRoute(q = route.query) {
  const a = q.createDateStart != null ? String(q.createDateStart).trim() : ''
  const b = q.createDateEnd != null ? String(q.createDateEnd).trim() : ''
  if (a && b) {
    searchForm.createDateStart = a
    searchForm.createDateEnd = b
    registerDateRange.value = [a, b]
  }
}

const pagination = reactive({
  page: 1,
  size: 20,
  total: 0
})

const userList = ref([])

function adminRoleLabel(row) {
  const r = row?.adminRole
  if (r === 'SUPER_ADMIN') return '超级管理员'
  if (r === 'VIEWER') return '只读运营'
  if (r === 'OPERATOR') return '运营管理'
  return r || '—'
}

const formData = reactive({
  id: null,
  username: '',
  password: '',
  realName: '',
  phone: '',
  email: '',
  gender: 0,
  role: 'USER',
  adminRole: 'OPERATOR',
  enabled: true
})

const formRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 3, max: 20, message: '用户名长度3-20个字符', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, message: '密码至少6个字符', trigger: 'blur' }
  ],
  phone: [
    { pattern: /^1[3-9]\d{9}$/, message: '请输入正确的手机号', trigger: 'blur' }
  ],
  email: [
    { type: 'email', message: '请输入正确的邮箱地址', trigger: 'blur' }
  ]
}

async function loadUsers() {
  loading.value = true
  try {
    const { page, size } = adminListPageSize(pagination.page, pagination.size)
    const params = {
      page,
      size,
      username: searchForm.username || undefined,
      phone: searchForm.phone || undefined,
      role: searchForm.role || undefined,
      enabled: searchForm.enabled === '' ? undefined : searchForm.enabled,
      createDateStart: searchForm.createDateStart || undefined,
      createDateEnd: searchForm.createDateEnd || undefined
    }
    const res = await adminApi.getUsers(params)
    const payload = res?.data
    const { rows, total } = parseAdminPagedPayload(payload, params.page, params.size)
    userList.value = rows
    pagination.total = total
  } catch (error) {
    console.error('加载用户列表失败:', error)
    // 模拟数据
    userList.value = [
      { id: 1, username: 'admin', realName: '管理员', phone: '13800138000', email: 'admin@example.com', role: 'ADMIN', enabled: true, createTime: '2024-01-01 10:00:00' },
      { id: 2, username: 'user1', realName: '张三', phone: '13900139001', email: 'zhangsan@example.com', role: 'USER', enabled: true, createTime: '2024-01-05 14:30:00' },
      { id: 3, username: 'user2', realName: '李四', phone: '13900139002', email: 'lisi@example.com', role: 'USER', enabled: false, createTime: '2024-01-10 09:15:00' }
    ]
    pagination.total = 3
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  pagination.page = 1
  loadUsers()
}

function resetSearch() {
  Object.assign(searchForm, {
    username: '',
    phone: '',
    role: '',
    enabled: '',
    createDateStart: '',
    createDateEnd: ''
  })
  registerDateRange.value = []
  handleSearch()
}

function handleSizeChange(size) {
  pagination.size = size
  loadUsers()
}

function handlePageChange(page) {
  pagination.page = page
  loadUsers()
}

function resetForm() {
  Object.assign(formData, {
    id: null,
    username: '',
    password: '',
    realName: '',
    phone: '',
    email: '',
    gender: 0,
    role: 'USER',
    adminRole: 'OPERATOR',
    enabled: true
  })
}

function openCreateDialog() {
  isEdit.value = false
  resetForm()
  dialogVisible.value = true
}

function openEditDialog(row) {
  isEdit.value = true
  const ar =
    String(row.username || '').toLowerCase() === 'admin'
      ? 'SUPER_ADMIN'
      : row.adminRole === 'VIEWER'
        ? 'VIEWER'
        : 'OPERATOR'
  Object.assign(formData, {
    id: row.id,
    username: row.username,
    password: '',
    realName: row.realName || '',
    phone: row.phone || '',
    email: row.email || '',
    gender: Number.isFinite(Number(row.gender)) ? Number(row.gender) : 0,
    role: row.role || 'USER',
    adminRole: ar,
    enabled: row.enabled !== false
  })
  dialogVisible.value = true
}

async function handleSubmit() {
  try {
    await formRef.value.validate()
  } catch (e) {
    return
  }

  submitting.value = true
  try {
    if (isEdit.value) {
      const uid = parsePositiveIntId(formData.id)
      if (uid == null) {
        ElMessage.error('用户ID无效')
        return
      }
      const updateData = { ...formData }
      delete updateData.password // 编辑时不修改密码
      delete updateData.id
      if (updateData.role !== 'ADMIN') {
        delete updateData.adminRole
      } else if (String(formData.username || '').toLowerCase() === 'admin') {
        delete updateData.adminRole
      }
      await adminApi.updateUser(uid, updateData)
      ElMessage.success('修改成功')
    } else {
      await adminApi.createUser(formData)
      ElMessage.success('创建成功')
    }
    dialogVisible.value = false
    loadUsers()
  } catch (error) {
    console.error('保存用户失败:', error)
    ElMessage.error(error.message || '保存失败')
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row) {
  if (row.role === 'ADMIN') {
    ElMessage.warning('不能删除管理员账户')
    return
  }
  const uid = parsePositiveIntId(row.id)
  if (uid == null) {
    ElMessage.error('用户ID无效')
    return
  }

  try {
    await ElMessageBox.confirm(
      `确定要删除用户 ${row.username} 吗？此操作不可恢复。`,
      '删除确认',
      { type: 'warning' }
    )
    await adminApi.deleteUser(uid)
    ElMessage.success('删除成功')
    loadUsers()
  } catch (error) {
    if (error !== 'cancel') {
      console.error('删除用户失败:', error)
      ElMessage.error(error.message || '删除失败')
    }
  }
}

async function handleResetPassword(row) {
  const uid = parsePositiveIntId(row.id)
  if (uid == null) {
    ElMessage.error('用户ID无效')
    return
  }
  try {
    await ElMessageBox.confirm(
      `确定要重置用户 ${row.username} 的密码吗？重置后密码为：123456`,
      '重置密码确认',
      { type: 'warning' }
    )
    await adminApi.resetPassword(uid)
    ElMessage.success('密码已重置为：123456')
  } catch (error) {
    if (error !== 'cancel') {
      console.error('重置密码失败:', error)
      ElMessage.error(error.message || '重置密码失败')
    }
  }
}

/** 使用 before-change，取消禁用时开关不会误滑到「关」 */
async function handleToggleBefore(row) {
  const uid = parsePositiveIntId(row.id)
  if (uid == null) {
    ElMessage.error('用户ID无效')
    return false
  }
  const next = !(row.enabled !== false)
  if (!next) {
    try {
      await ElMessageBox.confirm(
        `确定禁用用户「${row.username}」？禁用后该用户将无法登录前台与办理业务，可在后续重新启用。`,
        '禁用用户确认',
        { type: 'warning', confirmButtonText: '确认禁用', cancelButtonText: '取消' }
      )
    } catch {
      return false
    }
  }
  row.toggling = true
  try {
    await adminApi.toggleUserStatus(uid, next)
    row.enabled = next
    ElMessage.success(next ? '已启用' : '已禁用')
    return true
  } catch (error) {
    console.error('切换用户状态失败:', error)
    ElMessage.error(error.message || '操作失败')
    return false
  } finally {
    row.toggling = false
  }
}

async function handleExport() {
  try {
    const params = {
      username: searchForm.username || undefined,
      phone: searchForm.phone || undefined,
      role: searchForm.role || undefined,
      enabled: searchForm.enabled === '' ? undefined : searchForm.enabled,
      createDateStart: searchForm.createDateStart || undefined,
      createDateEnd: searchForm.createDateEnd || undefined
    }
    const blob = await adminApi.exportUsers(params)
    downloadBlob(blob, `用户列表_${Date.now()}.xlsx`)
    ElMessage.success('导出成功')
  } catch (error) {
    console.error('导出用户失败:', error)
    ElMessage.error(error.message || '导出失败')
  }
}

function downloadBlob(blobData, filename) {
  const url = window.URL.createObjectURL(blobData)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  window.URL.revokeObjectURL(url)
}

function genderText(value) {
  if (Number(value) === 1) return '男'
  if (Number(value) === 2) return '女'
  return '保密'
}

onMounted(() => {
  applyQueryFromRoute()
  loadUsers()
})

onBeforeRouteUpdate(to => {
  if (to.name !== 'AdminUsers') return
  applyQueryFromRoute(to.query)
  pagination.page = 1
  loadUsers()
})
</script>

<style scoped>
.flight-manage-page {
  max-width: 100%;
}

.page-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 20px;
}

.header-actions {
  display: flex;
  gap: 10px;
}

.dash-hint {
  margin-bottom: 12px;
}

.page-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 20px;
  font-weight: 600;
  color: #303133;
  margin: 0;
}

.filter-card {
  margin-bottom: 20px;
}

.table-card {
  margin-bottom: 20px;
}

.user-info {
  display: flex;
  align-items: center;
  gap: 8px;
}

.user-avatar {
  background-color: #409eff;
  color: #fff;
  font-weight: 600;
}

.pagination-wrapper {
  margin-top: 20px;
  display: flex;
  justify-content: flex-end;
}
</style>
