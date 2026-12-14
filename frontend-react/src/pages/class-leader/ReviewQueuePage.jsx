import { useEffect, useMemo, useState } from "react"
import { useNavigate } from "react-router-dom"
import { useReviewStore } from "../../stores/useReviewStore"
import { useAuthStore } from "../../stores/useAuthStore"
import StatusTag from "../../components/ui/StatusTag"
import Pagination from "../../components/ui/Pagination"
import { ActionViewButton, Button, Card, PageTitle, Table } from "../../components/ui/Primitives"
import { AlertCircle, CheckCircle2, Inbox, RefreshCw, Search, X } from "lucide-react"

export default function ReviewQueuePage() {
  const navigate = useNavigate()
  const { items, processedItems, loading, error, load } = useReviewStore()
  const user = useAuthStore((state) => state.user)

  const [activeTab, setActiveTab] = useState("PENDING") // "PENDING" | "PROCESSED"
  const [searchQuery, setSearchQuery] = useState("")
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)

  useEffect(() => {
    load(activeTab)
  }, [load, activeTab])

  const currentUserId = user?.id ? String(user.id) : null
  const currentUserCode = (user?.userCode || user?.code || "").trim().toLowerCase()
  const reviewerIsDeputy = (user?.positionTitle || "").toLowerCase().includes("lớp phó")

  const sourceList = activeTab === "PENDING" ? items : processedItems

  // BUS-CLS02-04 & BUS-CLS02-02
  const validQueueItems = useMemo(() => {
    return sourceList.filter((item) => {
      const studentId = item.raw?.studentId != null ? String(item.raw.studentId) : null
      const studentCode = (item.code || item.raw?.studentCode || "").trim().toLowerCase()

      if (currentUserId && studentId && studentId === currentUserId) return false
      if (currentUserCode && studentCode && studentCode === currentUserCode) return false
      if (
        activeTab === "PENDING" &&
        !reviewerIsDeputy &&
        (item.positionTitle || "").toLowerCase().includes("lớp trưởng")
      ) {
        return false
      }
      return true
    })
  }, [sourceList, currentUserId, currentUserCode, activeTab, reviewerIsDeputy])

  const filteredItems = useMemo(() => {
    const q = searchQuery.trim().toLowerCase()
    if (!q) return validQueueItems

    return validQueueItems.filter((item) => {
      const name = (item.name || "").toLowerCase()
      const code = (item.code || item.raw?.studentCode || "").toLowerCase()
      const className = (item.className || "").toLowerCase()
      return name.includes(q) || code.includes(q) || className.includes(q)
    })
  }, [validQueueItems, searchQuery])

  const pagedRows = useMemo(() => {
    const start = (page - 1) * pageSize
    return filteredItems.slice(start, start + pageSize)
  }, [filteredItems, page, pageSize])

  const columns = useMemo(() => {
    const cols = [
      { key: "stt", title: "STT", render: (_, i) => (page - 1) * pageSize + i + 1 },
      {
        key: "name",
        title: "Sinh viên",
        render: (r) => (
          <div>
            <div className="flex flex-wrap items-center gap-1.5">
              <span className="font-semibold text-slate-800">{r.name}</span>
              {r.positionTitle && (
                <span className="rounded bg-slate-100 border border-slate-200 px-1.5 py-0.5 text-[10px] font-semibold text-slate-700">
                  {r.positionTitle}
                </span>
              )}
              {activeTab === "PENDING" && r.hasDraftReview && (
                <span className="rounded bg-amber-100 border border-amber-200 px-1.5 py-0.5 text-[10px] font-bold text-amber-800">
                  Đang chấm dở
                </span>
              )}
            </div>
            {r.className && (
              <small className="block text-slate-400 text-xs">{r.className}</small>
            )}
          </div>
        ),
      },
      { key: "code", title: "Mã SV", render: (r) => <span className="font-mono text-xs">{r.code}</span> },
      { key: "submitted", title: "Ngày nộp" },
      {
        key: "score",
        title: "Tổng điểm SV",
        render: (r) => <span className="font-mono font-bold text-slate-800">{r.score}đ</span>,
      },
      {
        key: "status",
        title: "Trạng thái",
        render: (r) => <StatusTag status={r.status} />,
      },
    ]

    if (activeTab === "PROCESSED") {
      cols.push(
        {
          key: "processedBy",
          title: "Người xử lý",
          render: (r) => <span className="text-xs font-medium text-slate-700">{r.processedBy || "Cán bộ lớp"}</span>,
        },
        {
          key: "processedAt",
          title: "Thời điểm",
          render: (r) => <span className="text-xs text-slate-600">{r.processedAt || "—"}</span>,
        }
      )
    }

    cols.push({
      key: "action",
      title: "Thao tác",
      render: (r) => (
        <div className="flex items-center gap-1">
          <ActionViewButton
            label={activeTab === "PENDING" ? "Thẩm định phiếu" : "Xem chi tiết"}
            onClick={(e) => {
              e.stopPropagation()
              navigate(`/class-leader/review/${r.id}`)
            }}
          />
        </div>
      ),
    })

    return cols
  }, [activeTab, page, pageSize, navigate])

  return (
    <>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <PageTitle
          title="Duyệt phiếu lớp"
          description="Danh sách phiếu tự đánh giá ĐRL của sinh viên đang chờ ban cán sự lớp phê duyệt."
        />
        <Button
          variant="secondary"
          onClick={() => load(activeTab)}
          loading={loading}
          className="text-xs"
        >
          <RefreshCw className="size-3.5 mr-1" />
          Làm mới
        </Button>
      </div>

      <div className="mb-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3 border-b border-line pb-1">
        <div className="flex items-center gap-1">
          <button
            type="button"
            onClick={() => {
              setActiveTab("PENDING")
              setPage(1)
            }}
            className={`px-4 py-2.5 text-sm font-medium transition cursor-pointer ${
              activeTab === "PENDING"
                ? "border-b-2 border-brand text-brand"
                : "text-muted hover:text-ink"
            }`}
          >
            Đang chờ duyệt
            {activeTab === "PENDING" && (
              <span className="ml-1.5 rounded-full bg-brand-soft px-2 py-0.5 text-xs font-bold text-brand">
                {validQueueItems.length}
              </span>
            )}
          </button>
          <button
            type="button"
            onClick={() => {
              setActiveTab("PROCESSED")
              setPage(1)
            }}
            className={`px-4 py-2.5 text-sm font-medium transition cursor-pointer flex items-center gap-1.5 ${
              activeTab === "PROCESSED"
                ? "border-b-2 border-brand text-brand"
                : "text-muted hover:text-ink"
            }`}
          >
            <CheckCircle2 className="size-4" />
            Đã xử lý
            {activeTab === "PROCESSED" && (
              <span className="ml-1 rounded-full bg-emerald-100 px-2 py-0.5 text-xs font-bold text-emerald-800">
                {validQueueItems.length}
              </span>
            )}
          </button>
        </div>

        <div className="relative w-full sm:w-80 mb-2 sm:mb-0">
          <Search className="absolute left-3 top-1/2 -translate-y-1/2 size-4 text-slate-400" />
          <input
            type="text"
            value={searchQuery}
            onChange={(e) => {
              setSearchQuery(e.target.value)
              setPage(1)
            }}
            placeholder="Tìm kiếm theo mã sinh viên, họ tên..."
            className="w-full pl-9 pr-8 py-1.5 text-xs sm:text-sm rounded-lg border border-slate-200 bg-white placeholder-slate-400 focus:outline-none focus:ring-2 focus:ring-brand/20 focus:border-brand"
          />
          {searchQuery && (
            <button
              type="button"
              onClick={() => {
                setSearchQuery("")
                setPage(1)
              }}
              className="absolute right-2.5 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600"
              title="Xóa tìm kiếm"
            >
              <X className="size-3.5" />
            </button>
          )}
        </div>
      </div>

      {loading ? (
        <div className="rounded-lg border border-line bg-white p-12 text-center text-muted">
          <div className="animate-spin inline-block size-6 border-2 border-brand border-t-transparent rounded-full mb-3" />
          <p>Đang tải danh sách phiếu...</p>
        </div>
      ) : error ? (
        <Card className="p-12 text-center">
          <AlertCircle className="mx-auto size-10 text-rose-500 mb-3" />
          <h3 className="text-base font-semibold text-slate-800">Lỗi tải dữ liệu</h3>
          <p className="mt-1 text-sm text-slate-500">{error}</p>
          <Button variant="primary" className="mt-4" onClick={() => load(activeTab)}>
            <RefreshCw className="size-4" />
            Thử lại
          </Button>
        </Card>
      ) : validQueueItems.length === 0 ? (
        <div className="rounded-xl border border-line bg-white p-12 text-center text-muted shadow-2xs">
          <Inbox className="mx-auto size-12 text-slate-300 mb-3" />
          <h3 className="text-base font-semibold text-slate-700">Hàng đợi trống</h3>
          <p className="mt-1 text-sm text-slate-500">
            {activeTab === "PENDING"
              ? "Hiện không có phiếu rèn luyện nào đang ở trạng thái chờ lớp duyệt."
              : "Chưa có phiếu nào đã xử lý."}
          </p>
        </div>
      ) : filteredItems.length === 0 ? (
        <div className="rounded-xl border border-line bg-white p-12 text-center text-muted shadow-2xs">
          <Search className="mx-auto size-12 text-slate-300 mb-3" />
          <h3 className="text-base font-semibold text-slate-700">Không tìm thấy kết quả</h3>
          <p className="mt-1 text-sm text-slate-500">
            Không tìm thấy phiếu rèn luyện nào phù hợp với từ khóa "{searchQuery}".
          </p>
          <Button
            variant="secondary"
            className="mt-4 text-xs"
            onClick={() => {
              setSearchQuery("")
              setPage(1)
            }}
          >
            Xóa tìm kiếm
          </Button>
        </div>
      ) : (
        <div>
          <Table
            rows={pagedRows}
            onRow={(r) => navigate(`/class-leader/review/${r.id}`)}
            columns={columns}
          />
          <Pagination
            currentPage={page}
            pageSize={pageSize}
            totalItems={filteredItems.length}
            onPageChange={setPage}
            onPageSizeChange={setPageSize}
            className="mt-4 rounded-xl border border-line"
          />
        </div>
      )}
    </>
  )
}
