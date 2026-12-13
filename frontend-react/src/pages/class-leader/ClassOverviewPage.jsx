import { AlertCircle, Eye, FileDown, RefreshCw, Search } from "lucide-react"
import { useCallback, useEffect, useMemo, useState } from "react"
import { toast } from "react-hot-toast"
import StatCard from "../../components/ui/StatCard"
import StatusTag from "../../components/ui/StatusTag"
import {
  Button,
  Card,
  FilterBar,
  IconButton,
  PageTitle,
  Pagination,
  Select,
  Table,
} from "../../components/ui/Primitives"
import { client } from "../../lib/axios/client"

export default function ClassOverviewPage() {
  const [data, setData] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState("")
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)

  const [searchQuery, setSearchQuery] = useState("")
  const [appliedSearch, setAppliedSearch] = useState("")
  const [statusFilter, setStatusFilter] = useState("ALL")
  const [rankFilter, setRankFilter] = useState("ALL")

  const fetchClassOverview = useCallback(async () => {
    setLoading(true)
    setError("")
    try {
      const res = await client.get("/dashboard/class-leader")
      setData(res)
    } catch (err) {
      setError(err.message || "Lỗi khi tải dữ liệu tổng quan lớp")
      toast.error(err.message || "Lỗi khi tải dữ liệu tổng quan lớp")
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    fetchClassOverview()
  }, [fetchClassOverview])

  const students = data?.students || []

  const filteredStudents = useMemo(() => {
    const kw = appliedSearch.trim().toLowerCase()
    return students.filter((s) => {
      if (statusFilter !== "ALL") {
        if (statusFilter === "Chưa nộp") {
          if (s.status !== "Chưa nộp" && s.status !== "Soạn thảo") return false
        } else if (s.status !== statusFilter) {
          return false
        }
      }
      if (rankFilter !== "ALL" && s.rank !== rankFilter) {
        return false
      }
      if (kw) {
        const hay = `${s.name || ""} ${s.code || ""}`.toLowerCase()
        if (!hay.includes(kw)) return false
      }
      return true
    })
  }, [students, statusFilter, rankFilter, appliedSearch])

  const hasActiveFilter =
    appliedSearch.trim() !== "" || statusFilter !== "ALL" || rankFilter !== "ALL"

  const resetFilters = () => {
    setSearchQuery("")
    setAppliedSearch("")
    setStatusFilter("ALL")
    setRankFilter("ALL")
    setPage(1)
  }

  const handleProgressGroupClick = (targetStatus) => {
    setStatusFilter((prev) => (prev === targetStatus ? "ALL" : targetStatus))
    setPage(1)
  }

  if (loading) {
    return <div className="p-8 text-center text-muted">Đang tải dữ liệu tổng quan lớp...</div>
  }

  if (error) {
    return (
      <Card className="flex flex-col items-center justify-center p-12 text-center">
        <AlertCircle className="size-10 text-rose-500 mb-3" />
        <h3 className="text-base font-semibold text-slate-800">Không thể tải tổng quan lớp</h3>
        <p className="mt-1 text-sm text-slate-500">{error}</p>
        <Button variant="primary" className="mt-4" onClick={fetchClassOverview}>
          <RefreshCw className="size-4" />
          Thử lại
        </Button>
      </Card>
    )
  }

  const totalStudents = data?.totalStudents || 0
  const completedCount = data?.completedCount || 0
  const pendingCount = data?.pendingCount || 0
  const averageScore = data?.averageScore > 0 ? data.averageScore.toFixed(1) : "—"
  const completedRate = totalStudents > 0 ? ((completedCount * 100) / totalStudents).toFixed(1) : "0"

  const pb = data?.progressBreakdown || {
    notSubmitted: 0,
    waitingClass: 0,
    waitingDean: 0,
    completed: 0,
    rejected: 0,
  }
  const totalBar = Math.max(
    1,
    pb.notSubmitted + pb.waitingClass + pb.waitingDean + pb.completed + pb.rejected
  )

  const rankingDistribution = data?.rankingDistribution || [
    { label: "XS", percent: 0 },
    { label: "Tốt", percent: 0 },
    { label: "Khá", percent: 0 },
    { label: "TB", percent: 0 },
    { label: "Yếu", percent: 0 },
    { label: "Kém", percent: 0 },
  ]

  // Xuất Excel chuẩn đầy đủ cột theo BUS-CLS01-03
  const handleExport = () => {
    try {
      const escapeHtml = (v) =>
        String(v ?? "")
          .replace(/&/g, "&amp;")
          .replace(/</g, "&lt;")
          .replace(/>/g, "&gt;")
      const tableRows = filteredStudents
        .map(
          (s, i) => `
          <tr>
            <td>${i + 1}</td>
            <td>${escapeHtml(s.name)}</td>
            <td>${escapeHtml(s.code)}</td>
            <td>${escapeHtml(s.academicCohort || "—")}</td>
            <td>${escapeHtml(s.departmentName || "—")}</td>
            <td>${escapeHtml(s.className || data?.classCode || "")}</td>
            <td>${s.score != null ? s.score : "—"}</td>
            <td>${escapeHtml(s.rank || "—")}</td>
          </tr>`
        )
        .join("")

      const html = `\uFEFF<html xmlns:o="urn:schemas-microsoft-com:office:office" xmlns:x="urn:schemas-microsoft-com:office:excel" xmlns="http://www.w3.org/TR/REC-html40">
        <head><meta charset="UTF-8"></head>
        <body>
          <table border="1">
            <thead>
              <tr>
                <th>STT</th>
                <th>Họ tên</th>
                <th>Mã SV</th>
                <th>Niên khóa</th>
                <th>Khoa</th>
                <th>Lớp</th>
                <th>Tổng điểm</th>
                <th>Xếp loại</th>
              </tr>
            </thead>
            <tbody>${tableRows}</tbody>
          </table>
        </body>
      </html>`

      const blob = new Blob([html], { type: "application/vnd.ms-excel;charset=utf-8;" })
      const url = URL.createObjectURL(blob)
      const link = document.createElement("a")
      const semSlug = (data?.semesterName || "HK").replace(/[^a-zA-Z0-9_-]+/g, "_")
      link.href = url
      link.download = `Bang_diem_DRL_${data?.classCode || "Lop"}_${semSlug}.xls`
      document.body.appendChild(link)
      link.click()
      document.body.removeChild(link)
      setTimeout(() => URL.revokeObjectURL(url), 1000)
      toast.success("Đã xuất bảng điểm lớp thành công!")
    } catch {
      toast.error("Lỗi khi xuất file Excel")
    }
  }

  const progressGroups = [
    { label: "Chưa nộp", value: pb.notSubmitted, filterKey: "Chưa nộp", color: "text-slate-800" },
    { label: "Chờ lớp", value: pb.waitingClass, filterKey: "Chờ lớp duyệt", color: "text-slate-800" },
    { label: "Chờ khoa", value: pb.waitingDean, filterKey: "Chờ khoa duyệt", color: "text-slate-800" },
    { label: "Hoàn tất", value: pb.completed, filterKey: "Hoàn tất", color: "text-emerald-700" },
    { label: "Trả lại", value: pb.rejected, filterKey: "Đã chuyển trả", color: "text-brand" },
  ]

  return (
    <>
      <PageTitle
        title={`Tổng quan lớp ${data?.classCode || ""}`}
        description={data?.semesterName || "Học kỳ đánh giá"}
        action={
          <Button variant="primary" onClick={handleExport}>
            <FileDown className="size-4" />
            Xuất Excel
          </Button>
        }
      />

      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <StatCard label="Tổng sinh viên" value={totalStudents} />
        <StatCard label="Đã hoàn tất" value={completedCount} note={`${completedRate}% sĩ số`} />
        <StatCard label="Chờ duyệt" value={pendingCount} />
        <StatCard label="Điểm ĐRL trung bình" value={averageScore} />
      </div>

      <div className="mt-4 grid gap-4 lg:grid-cols-2">
        <Card>
          <div className="flex items-center justify-between">
            <h2 className="font-semibold text-slate-800">Tiến độ nộp và duyệt</h2>
            <span className="text-[11px] text-muted">Bấm vào nhóm để lọc bảng</span>
          </div>
          <div className="mt-5 flex h-4 overflow-hidden rounded-full bg-line">
            <span
              title={`Chưa nộp: ${pb.notSubmitted}`}
              style={{ width: `${(pb.notSubmitted * 100) / totalBar}%` }}
              className="bg-disabled transition-all"
            />
            <span
              title={`Chờ lớp: ${pb.waitingClass}`}
              style={{ width: `${(pb.waitingClass * 100) / totalBar}%` }}
              className="bg-muted transition-all"
            />
            <span
              title={`Chờ khoa: ${pb.waitingDean}`}
              style={{ width: `${(pb.waitingDean * 100) / totalBar}%` }}
              className="bg-night transition-all"
            />
            <span
              title={`Hoàn tất: ${pb.completed}`}
              style={{ width: `${(pb.completed * 100) / totalBar}%` }}
              className="bg-emerald-600 transition-all"
            />
            <span
              title={`Trả lại: ${pb.rejected}`}
              style={{ width: `${(pb.rejected * 100) / totalBar}%` }}
              className="bg-brand transition-all"
            />
          </div>
          <div className="mt-4 grid grid-cols-5 gap-2 text-center text-xs">
            {progressGroups.map((g) => {
              const active = statusFilter === g.filterKey
              return (
                <button
                  key={g.filterKey}
                  type="button"
                  onClick={() => handleProgressGroupClick(g.filterKey)}
                  className={`rounded-lg p-1.5 transition cursor-pointer ${
                    active ? "bg-brand-soft ring-1 ring-brand" : "hover:bg-slate-50"
                  }`}
                >
                  <span className="block">{g.label}</span>
                  <b className={`text-sm ${g.color}`}>{g.value}</b>
                </button>
              )
            })}
          </div>
        </Card>

        <Card>
          <h2 className="font-semibold text-slate-800">Phân bố xếp loại</h2>
          <div className="mt-5 flex h-28 items-end justify-around gap-3">
            {rankingDistribution.map((item, i) => {
              const v = Math.min(100, Math.max(0, item.percent || 0))
              return (
                <div
                  key={item.label || i}
                  className="flex h-full flex-1 flex-col justify-end text-center"
                >
                  <span className="text-xs font-semibold text-slate-700">{v}%</span>
                  <span
                    className="mt-1 bg-muted rounded-t transition-all duration-300"
                    style={{ height: `${Math.max(4, v)}%` }}
                  />
                  <span className="mt-1 truncate text-[11px] font-medium text-muted">
                    {item.label}
                  </span>
                </div>
              )
            })}
          </div>
        </Card>
      </div>

      <div className="mt-4">
        <FilterBar
          searchPlaceholder="Tìm theo họ tên hoặc mã sinh viên..."
          searchQuery={searchQuery}
          onSearchChange={setSearchQuery}
          onSearch={() => {
            setAppliedSearch(searchQuery)
            setPage(1)
          }}
          onReset={resetFilters}
          cols={2}
        >
          <Select
            label="Trạng thái"
            value={statusFilter}
            onChange={(e) => {
              setStatusFilter(e.target.value)
              setPage(1)
            }}
          >
            <option value="ALL">Tất cả trạng thái</option>
            <option value="Chưa nộp">Chưa nộp / Soạn thảo</option>
            <option value="Chờ lớp duyệt">Chờ lớp duyệt</option>
            <option value="Chờ khoa duyệt">Chờ khoa duyệt</option>
            <option value="Hoàn tất">Hoàn tất</option>
            <option value="Đã chuyển trả">Đã chuyển trả</option>
          </Select>
          <Select
            label="Xếp loại"
            value={rankFilter}
            onChange={(e) => {
              setRankFilter(e.target.value)
              setPage(1)
            }}
          >
            <option value="ALL">Tất cả xếp loại</option>
            <option value="Xuất sắc">Xuất sắc</option>
            <option value="Tốt">Tốt</option>
            <option value="Khá">Khá</option>
            <option value="Trung bình">Trung bình</option>
            <option value="Yếu">Yếu</option>
            <option value="Kém">Kém</option>
          </Select>
        </FilterBar>

        {filteredStudents.length === 0 && hasActiveFilter ? (
          <Card className="flex flex-col items-center justify-center p-12 text-center">
            <Search className="size-10 text-slate-300 mb-3" />
            <h3 className="text-base font-semibold text-slate-800">Không có kết quả lọc</h3>
            <Button variant="secondary" className="mt-3" onClick={resetFilters}>
              Xóa bộ lọc
            </Button>
          </Card>
        ) : (
          <>
            <Table
              rows={filteredStudents.slice((page - 1) * pageSize, page * pageSize)}
              columns={[
                { key: "stt", title: "STT", render: (_, i) => (page - 1) * pageSize + i + 1 },
                { key: "name", title: "Họ tên" },
                {
                  key: "code",
                  title: "Mã SV",
                  render: (r) => <span className="font-mono text-xs">{r.code}</span>,
                },
                {
                  key: "academicCohort",
                  title: "Niên khóa",
                  render: (r) => r.academicCohort || "—",
                },
                {
                  key: "departmentName",
                  title: "Khoa",
                  render: (r) => r.departmentName || "—",
                },
                { key: "className", title: "Lớp", render: (r) => r.className },
                {
                  key: "score",
                  title: "Tổng điểm",
                  render: (r) =>
                    r.score != null ? <span className="font-semibold">{r.score}</span> : "—",
                },
                { key: "rank", title: "Xếp loại", render: (r) => r.rank || "—" },
                {
                  key: "status",
                  title: "Trạng thái",
                  render: (r) => <StatusTag status={r.status} />,
                },
                {
                  key: "action",
                  title: "Thao tác",
                  render: (r) => {
                    const isCompleted = r.status === "Hoàn tất"
                    return (
                      <IconButton
                        label={
                          isCompleted
                            ? "Xem PDF chính thức"
                            : "Chưa hoàn tất ký (ERR-046)"
                        }
                        disabled={!isCompleted || !r.pdfFileUrl}
                        onClick={() => {
                          if (r.pdfFileUrl) window.open(r.pdfFileUrl, "_blank")
                        }}
                      >
                        <Eye className="size-4" />
                      </IconButton>
                    )
                  },
                },
              ]}
            />

            <Pagination
              currentPage={page}
              pageSize={pageSize}
              totalItems={filteredStudents.length}
              onPageChange={setPage}
              onPageSizeChange={setPageSize}
              className="mt-4 rounded-xl border border-line"
            />
          </>
        )}
      </div>
    </>
  )
}
