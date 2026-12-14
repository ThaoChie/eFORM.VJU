import { client } from "../lib/axios/client"

export const reviewService = {
  // Lấy danh sách phiếu chờ duyệt hoặc đã xử lý của lớp hoặc khoa
  async list(page = 0, size = 50, tab = "PENDING") {
    const res = await client.get("/workflow/pending-queue", {
      params: { page, size, tab },
    })

    const formatDt = (val) =>
      val
        ? new Date(val).toLocaleString("vi-VN", {
            day: "2-digit",
            month: "2-digit",
            year: "numeric",
            hour: "2-digit",
            minute: "2-digit",
          })
        : "—"

    const rawList = res?.content || (Array.isArray(res) ? res : [])
    return rawList.map((item, index) => ({
      id: String(item.id),
      key: String(item.id || index),
      name: item.studentName || "Sinh viên",
      code: item.studentCode || `SV${item.id}`,
      positionTitle: item.studentPositionTitle || "",
      className: item.className || "",
      submitted: formatDt(item.submittedAt),
      processedBy: item.processedBy || "",
      processedAt: formatDt(item.processedAt),
      score: item.studentTotal != null ? Number(item.studentTotal) : 0,
      classScore: item.classTotal != null ? Number(item.classTotal) : null,
      status: item.status || "SUBMITTED",
      hasDraftReview: Boolean(item.hasDraftReview),
      draft: item.status === "DRAFT",
      raw: item,
    }))
  },

  // Lấy chi tiết phiếu duyệt từ API
  async getDetail(id) {
    const res = await client.get(`/workflow/forms/${id}`)
    return res
  },

  // Lấy danh sách phiếu của một lô lớp (cả chờ ký và đã ký)
  async getBatchForms(classId, status = "ALL") {
    try {
      const res = await client.get(`/workflow/batches/${classId}/forms`, {
        params: { status },
      })
      const rawList = res?.content || (Array.isArray(res) ? res : [])
      return rawList.map((item, index) => ({
        id: String(item.id),
        key: String(item.id || index),
        name: item.studentName || "Sinh viên",
        code: item.studentCode || `SV${item.id}`,
        className: item.className || "",
        submitted: item.submittedAt
          ? new Date(item.submittedAt).toLocaleDateString("vi-VN", {
              day: "2-digit",
              month: "2-digit",
              year: "numeric",
            })
          : "—",
        score: item.studentTotal != null ? Number(item.studentTotal) : 0,
        classScore: item.classTotal != null ? Number(item.classTotal) : null,
        status: item.status || "CLASS_APPROVED",
        draft: item.status === "DRAFT",
        raw: item,
      }))
    } catch {
      // Fallback nếu API mới gặp sự cố tạm thời
      return this.list(0, 200)
    }
  },

  // Lưu nháp điểm chấm cấp lớp (giữ nguyên SUBMITTED)
  async saveClassDraft(id, payload) {
    return await client.post(`/workflow/${id}/class/draft`, payload)
  },

  // Duyệt cấp lớp kèm chữ ký điện tử
  async classApprove(id, payload) {
    return await client.post(`/workflow/${id}/class/approve`, payload)
  },

  // Trả lại phiếu
  async reject(id, reason) {
    return await client.post(`/workflow/${id}/reject`, {
      rejectReason: reason,
      reason: reason,
    })
  },
}
