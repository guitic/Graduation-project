<template>
  <div v-loading="loading" class="mc-page">
    <div class="mc-page-head">
      <div>
        <div class="mc-page-title">我的学生</div>
        <div class="mc-page-sub">由教务分配给我的指导对象，显示档案与已点评情况</div>
      </div>
      <el-tag type="info" effect="plain" round>共 {{ students.length }} 人</el-tag>
    </div>

    <div class="mc-card stats-card">
      <div class="st">
        <b class="mc-mono">{{ students.length }}</b
        ><span>指导学生</span>
      </div>
      <div class="st">
        <b class="mc-mono">{{ classCount }}</b
        ><span>覆盖班级</span>
      </div>
    </div>

    <div class="mc-card table-card">
      <el-table :data="students" stripe row-key="id" style="width: 100%">
        <el-table-column label="姓名" width="160">
          <template #default="{ row }"
            ><b>{{ row.name }}</b></template
          >
        </el-table-column>
        <el-table-column prop="studentNo" label="学号" width="200" />
        <el-table-column prop="clazzName" label="所属班级" min-width="200" />
      </el-table>
      <div v-if="!students.length && !loading" class="mini-empty">
        暂无分配给你的学生，请联系教务管理员
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { myStudents } from '../../api/person'

const loading = ref(false)
const students = ref([])
const classCount = computed(
  () => new Set(students.value.map((s) => s.clazzName).filter(Boolean)).size
)

async function load() {
  loading.value = true
  try {
    students.value = (await myStudents()) || []
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.stats-card {
  display: flex;
  gap: 40px;
  padding: 18px 24px;
  margin-bottom: 16px;
}
.st {
  display: flex;
  flex-direction: column;
}
.st b {
  font-size: 24px;
  color: var(--mc-text-1);
}
.st span {
  font-size: 12px;
  color: var(--mc-text-3);
  margin-top: 4px;
}
.table-card {
  padding: 4px;
}
.mini-empty {
  padding: 32px;
  text-align: center;
  color: var(--mc-text-3);
  font-size: 13px;
}
</style>
