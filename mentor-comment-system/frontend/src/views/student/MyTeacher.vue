<template>
  <div v-loading="loading" class="mc-page">
    <div class="mc-page-head">
      <div>
        <div class="mc-page-title">我的导师</div>
        <div class="mc-page-sub">根据你收到的点评汇总的指导导师信息</div>
      </div>
    </div>

    <div v-for="t in teachers" :key="t.name" class="mc-card teacher-card">
      <div class="tc-top">
        <div class="avatar">{{ t.name?.slice(0, 1) || '导' }}</div>
        <div class="tc-id">
          <div class="tc-name">{{ t.name }}</div>
          <div class="tc-role">学业导师</div>
        </div>
        <el-tag type="info" effect="plain" round>{{ t.count }} 条点评</el-tag>
      </div>
      <div class="tc-stats">
        <div>
          <b class="mc-mono">{{ t.count }}</b
          ><span>点评数</span>
        </div>
        <div>
          <b class="mc-mono">{{ t.terms.length }}</b
          ><span>涉及学期</span>
        </div>
        <div>
          <b class="mc-mono">{{ t.lastDate }}</b
          ><span>最近点评</span>
        </div>
      </div>
      <div class="tc-terms">
        <span class="tc-label">覆盖学期</span>
        <el-tag v-for="term in t.terms" :key="term" size="small" effect="plain">{{ term }}</el-tag>
      </div>
    </div>

    <div v-if="!loading && !teachers.length" class="mc-card">
      <EmptyHint
        icon="UserFilled"
        title="暂无导师信息"
        desc="导师提交点评并经审核发布后，这里会显示指导你的导师。"
      />
    </div>

    <div class="mc-card note-card">
      <div class="sec-title">说明</div>
      <p>
        本页根据你收到的已发布点评自动汇总，导师信息来源于点评记录。如需调整指导关系，请联系教务管理员。
      </p>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import EmptyHint from '../../components/EmptyHint.vue'
import { pageStudent } from '../../api/comment'
import { fmtDate } from '../../utils/status'

const loading = ref(false)
const comments = ref([])

const teachers = computed(() => {
  const map = {}
  for (const c of comments.value) {
    const name = c.teacherName || '导师'
    if (!map[name]) map[name] = { name, count: 0, terms: new Set(), lastAt: '' }
    const g = map[name]
    g.count += 1
    if (c.term) g.terms.add(c.term)
    const t = c.publishedAt || c.createdAt || ''
    if (t > g.lastAt) g.lastAt = t
  }
  return Object.values(map).map((g) => ({
    name: g.name,
    count: g.count,
    terms: [...g.terms],
    lastDate: g.lastAt ? fmtDate(g.lastAt) : '—'
  }))
})

async function load() {
  loading.value = true
  try {
    const r = await pageStudent({ page: 1, size: 200 })
    comments.value = r.records || []
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.teacher-card {
  padding: 20px 24px;
  margin-bottom: 16px;
  max-width: 720px;
}
.tc-top {
  display: flex;
  align-items: center;
  gap: 14px;
}
.avatar {
  width: 52px;
  height: 52px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 20px;
  font-weight: 600;
  color: var(--mc-on-primary);
  background: linear-gradient(135deg, var(--mc-primary), var(--mc-primary-2));
}
.tc-id {
  flex: 1;
}
.tc-name {
  font-size: 16px;
  font-weight: 600;
  color: var(--mc-text-1);
}
.tc-role {
  font-size: 12px;
  color: var(--mc-text-3);
  margin-top: 3px;
}
.tc-stats {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 12px;
  margin: 18px 0;
}
.tc-stats div {
  display: flex;
  flex-direction: column;
  padding: 12px;
  background: var(--mc-surface-2);
  border-radius: var(--mc-radius-sm);
}
.tc-stats b {
  font-size: 20px;
  color: var(--mc-text-1);
}
.tc-stats span {
  font-size: 12px;
  color: var(--mc-text-3);
  margin-top: 4px;
}
.tc-terms {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.tc-label {
  font-size: 12px;
  color: var(--mc-text-3);
}
.note-card {
  padding: 18px;
  max-width: 720px;
  margin-top: 16px;
}
.sec-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--mc-text-1);
  margin-bottom: 8px;
}
.note-card p {
  font-size: 12px;
  line-height: 1.8;
  color: var(--mc-text-2);
  margin: 0;
}
</style>
