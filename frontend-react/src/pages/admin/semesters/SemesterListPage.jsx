import { CalendarRange, Download, Pencil, Plus, Search, Trash2 } from "lucide-react"
import { useEffect, useMemo, useState } from "react"
import toast from "react-hot-toast"
import { semesterService } from "../../../services/semester-service"
import { Button, Card, Input, Modal, Pagination, ResetFilterButton, Select } from "../../../components/ui/Primitives"
import StatusTag from "../../../components/ui/StatusTag"

export default function SemesterListPage() {
  const [items, setItems] = useState([])
  const [loading, setLoading] = useState(true)
  const [keyword, setKeyword] = useState("")
  const [statusFilter, setStatusFilter] = useState("ALL")
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)
  const [modalOpen, setModalOpen] = useState(false)
  const [editing, setEditing] = useState(null)
  const [saving, setSaving] = useState(false)
  const [form, setForm] = useState({
    semesterCode: "",
    semesterName: "",
    academicYear: "2026-2027",
    startDate: "",
    endDate: "",
    isActive: true,
  })

  const load = async () => {
    setLoading(true)
    try {
      const res = await semesterService.list()
      setItems(Array.isArray(res) ? res : res?.data || [])
    } catch (err) {
      toast.error(err.message || "Không thể tải danh mục học kỳ")
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    load()
  }, [])

  const filtered = useMemo(() => {
    const q = keyword.trim().toLowerCase()
    return items.filter((s) => {
      if (statusFilter === "ACTIVE" && !s.isActive) return false
      if (statusFilter === "INACTIVE" && s.isActive) return false
      if (!q) return true
      return (
        (s.semesterCode || "").toLowerCase().includes(q) ||
        (s.semesterName || "").toLowerCase().includes(q) ||
        (s.academicYear || "").toLowerCase().includes(q)
      )
    })
  }, [items, keyword, statusFilter])

  const paginated = useMemo(() => {
    const start = (page - 1) * pageSize
    return filtered.slice(start, start + pageSize)
  }, [filtered, page, pageSize])

  const handleResetFilters = () => {
    setKeyword("")
    setStatusFilter("ALL")
    setPage(1)
  }

  const handleDelete = async (item) => {
    if (!window.confirm(`Bạn có chắc chắn muốn xóa học kỳ "${item.semesterName}" (${item.semesterCode})?`)) {
      return
    }
    try {
      await semesterService.delete(item.id)
      toast.success("Đã xóa học kỳ thành công!")
      load()
    } catch (err) {
      toast.error(err.response?.data?.message || err.message || "Không thể xóa học kỳ")
    }
  }

  const openCreate = () => {
    setEditing(null)
    setForm({
      semesterCode: "",
      semesterName: "",
      academicYear: "2026-2027",
      startDate: "",
      endDate: "",
      isActive: true,
    })
    setModalOpen(true)
  }

  const openEdit = (item) => {
    setEditing(item)
    setForm({
      semesterCode: item.semesterCode || "",
      semesterName: item.semesterName || "",
      academicYear: item.academicYear || "2026-2027",
      startDate: item.startDate ? String(item.startDate).slice(0, 10) : "",
      endDate: item.endDate ? String(item.endDate).slice(0, 10) : "",
      isActive: Boolean(item.isActive),
    })
    setModalOpen(true)
  }

  const handleSave = async (e) => {
    e.preventDefault()
    const code = form.semesterCode.trim().toUpperCase()
    if (!code || /\s/.test(code)) {
      toast.error("BR-SEM-01: Mã học kỳ bắt buộc, viết hoa và không chứa khoảng trắng.")
      return
    }
    if (!form.semesterName.trim()) {
      toast.error("Vui lòng nhập tên học kỳ.")
      return
    }
    if (!form.academicYear.trim()) {
      toast.error("Vui lòng nhập năm học.")
      return
    }
    if (!form.startDate || !form.endDate) {
      toast.error("BR-SEM-02: Ngày bắt đầu và ngày kết thúc học kỳ là bắt buộc.")
      return
    }
    if (form.startDate >= form.endDate) {
      toast.error("BR-SEM-02: Ngày bắt đầu học kỳ phải nhỏ hơn ngày kết thúc.")
      return
    }
    setSaving(true)
    try {
      const payload = { ...form, semesterCode: code }
      if (editing) {
        await semesterService.update(editing.id, payload)
        toast.success("Cập nhật học kỳ thành công!")
      } else {
        await semesterService.create(payload)
        toast.success("Thêm học kỳ mới thành công!")
      }
      setModalOpen(false)
      load()
    } catch (err) {
      toast.error(err.message || "Không thể lưu học kỳ")
    } finally {
      setSaving(false)
    }
  }

  const handleExport = () => {
    const header = ["STT", "Mã học kỳ", "Tên học kỳ", "Năm học", "Ngày bắt đầu", "Ngày kết thúc", "Trạng thái"]
    const rows = filtered.map((s, idx) => [
      idx + 1,
      s.semesterCode || "",
      s.semesterName || "",
      s.academicYear || "",
      s.startDate ? String(s.startDate).slice(0, 10) : "",
      s.endDate ? String(s.endDate).slice(0, 10) : "",
      s.isActive ? "Hiệu lực" : "Vô hiệu hóa",
    ])
    const csv = "\uFEFF" + [header, ...rows].map((r) => r.map((c) => `"${String(c).replace(/"/g, '""')}"`).join(",")).join("\n")
    const blob = new Blob([csv], { type: "text/csv;charset=utf-8;" })
    const url = URL.createObjectURL(blob)
    const a = document.createElement("a")
    a.href = url
    a.download = "Danh_muc_hoc_ky.csv"
    a.click()
    URL.revokeObjectURL(url)
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-bold text-ink flex items-center gap-2">
            <CalendarRange className="size-5 text-brand" />
            Danh mục Học kỳ
          </h1>
          <p className="text-xs text-muted mt-0.5">
            Quản lý học kỳ chuẩn hóa dùng chung cho Biểu mẫu và Kỳ chấm ĐRL (UC-ADM-10)
          </p>
        </div>
        <div className="flex items-center gap-2">
          <Button variant="secondary" onClick={handleExport}>
            <Download className="size-4" />
            Xuất Excel
          </Button>
          <Button variant="primary" onClick={openCreate}>
            <Plus className="size-4" />
            Thêm mới học kỳ
          </Button>
        </div>
      </div>

      <Card>
        <div className="flex flex-wrap items-center gap-3 mb-4">
          <div className="relative flex-1 min-w-[220px]">
            <Search className="size-4 text-muted absolute left-3 top-1/2 -translate-y-1/2" />
            <Input
              value={keyword}
              onChange={(e) => {
                setKeyword(e.target.value)
                setPage(1)
              }}
              placeholder="Tìm theo mã, tên học kỳ, năm học..."
              className="pl-9"
            />
          </div>
          <Select
            value={statusFilter}
            onChange={(e) => {
              setStatusFilter(e.target.value)
              setPage(1)
            }}
            className="w-44"
          >
            <option value="ALL">Tất cả trạng thái</option>
            <option value="ACTIVE">Hiệu lực</option>
            <option value="INACTIVE">Vô hiệu hóa</option>
          </Select>
          <ResetFilterButton onClick={handleResetFilters} />
        </div>

        {loading ? (
          <p className="text-sm text-muted py-6 text-center">Đang tải danh mục học kỳ...</p>
        ) : filtered.length === 0 ? (
          <p className="text-sm text-muted py-6 text-center">Không có học kỳ phù hợp.</p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-sm text-left border-collapse">
              <thead>
                <tr className="border-b border-line text-xs text-muted">
                  <th className="py-2.5 pr-3">STT</th>
                  <th className="py-2.5 pr-3">Mã học kỳ</th>
                  <th className="py-2.5 pr-3">Tên học kỳ</th>
                  <th className="py-2.5 pr-3">Năm học</th>
                  <th className="py-2.5 pr-3">Thời gian</th>
                  <th className="py-2.5 pr-3">Trạng thái</th>
                  <th className="py-2.5 text-right">Thao tác</th>
                </tr>
              </thead>
              <tbody>
                {paginated.map((s, idx) => (
                  <tr key={s.id} className="border-b border-slate-100 hover:bg-canvas/50">
                    <td className="py-2.5 pr-3 text-muted">{(page - 1) * pageSize + idx + 1}</td>
                    <td className="py-2.5 pr-3 font-mono font-semibold text-ink">{s.semesterCode}</td>
                    <td className="py-2.5 pr-3 font-medium text-ink">{s.semesterName}</td>
                    <td className="py-2.5 pr-3 text-slate-600">{s.academicYear}</td>
                    <td className="py-2.5 pr-3 text-xs text-slate-600">
                      {s.startDate ? String(s.startDate).slice(0, 10) : "—"} → {s.endDate ? String(s.endDate).slice(0, 10) : "—"}
                    </td>
                    <td className="py-2.5 pr-3">
                      <StatusTag status={s.isActive ? "ACTIVE" : "INACTIVE"} />
                    </td>
                    <td className="py-2.5 text-right">
                      <div className="inline-flex items-center gap-1.5 justify-end">
                        <Button variant="secondary" className="h-8 px-2.5 text-xs" onClick={() => openEdit(s)}>
                          <Pencil className="size-3.5" />
                          Sửa
                        </Button>
                        <Button variant="danger" className="h-8 px-2.5 text-xs" onClick={() => handleDelete(s)}>
                          <Trash2 className="size-3.5" />
                          Xóa
                        </Button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
            <Pagination
              currentPage={page}
              pageSize={pageSize}
              totalItems={filtered.length}
              onPageChange={setPage}
              onPageSizeChange={(nextSize) => {
                setPageSize(nextSize)
                setPage(1)
              }}
              className="mt-4 rounded-xl border border-line"
            />
          </div>
        )}
      </Card>

      <Modal
        open={modalOpen}
        onClose={() => setModalOpen(false)}
        title={editing ? "Chỉnh sửa học kỳ" : "Thêm mới học kỳ"}
      >
        <form onSubmit={handleSave} className="space-y-3 py-1">
          <div>
            <label className="block text-xs font-medium text-ink mb-1">Mã học kỳ *</label>
            <Input
              value={form.semesterCode}
              onChange={(e) => setForm((f) => ({ ...f, semesterCode: e.target.value.toUpperCase() }))}
              placeholder="VD: HK1_2026_2027"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-ink mb-1">Tên học kỳ *</label>
            <Input
              value={form.semesterName}
              onChange={(e) => setForm((f) => ({ ...f, semesterName: e.target.value }))}
              placeholder="VD: Học kỳ 1 năm học 2026-2027"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-ink mb-1">Năm học *</label>
            <Input
              value={form.academicYear}
              onChange={(e) => setForm((f) => ({ ...f, academicYear: e.target.value }))}
              placeholder="2026-2027"
            />
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-medium text-ink mb-1">Ngày bắt đầu</label>
              <Input
                type="date"
                value={form.startDate}
                onChange={(e) => setForm((f) => ({ ...f, startDate: e.target.value }))}
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-ink mb-1">Ngày kết thúc</label>
              <Input
                type="date"
                value={form.endDate}
                onChange={(e) => setForm((f) => ({ ...f, endDate: e.target.value }))}
              />
            </div>
          </div>
          <label className="flex items-center gap-2 text-xs font-medium text-ink pt-1">
            <input
              type="checkbox"
              checked={form.isActive}
              onChange={(e) => setForm((f) => ({ ...f, isActive: e.target.checked }))}
            />
            Kích hoạt (Hiệu lực)
          </label>
          <div className="flex justify-end gap-2 pt-2">
            <Button type="button" variant="secondary" onClick={() => setModalOpen(false)}>
              Hủy
            </Button>
            <Button type="submit" variant="primary" loading={saving}>
              Lưu học kỳ
            </Button>
          </div>
        </form>
      </Modal>
    </div>
  )
}
