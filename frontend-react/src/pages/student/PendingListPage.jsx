import {
  AlertCircle,
  Clock,
  Inbox,
  Loader2,
  RefreshCw,
  Search,
  Send,
  Trash2,
} from "lucide-react"
import { useCallback, useEffect, useMemo, useState } from "react"
import { useNavigate } from "react-router-dom"
import { toast } from "react-hot-toast"
import { submissionService } from "../../services/submission-service"
import { useAuthStore } from "../../stores/useAuthStore"
import StatusTag from "../../components/ui/StatusTag"
import Pagination from "../../components/ui/Pagination"
import {
  ActionEditButton,
  ActionViewButton,
  Button,
  Card,
  FilterBar,
  IconButton,
  Modal,
  PageTitle,
  Select,
  Table,
} from "../../components/ui/Primitives"

const STATE_KEY = "drl_student_pending_state"

const formatDateTime = (d) => {
  if (!d) return "—"
  try {
    return new Date(d).toLocaleString("vi-VN", {
      day: "2-digit",
      month: "2-digit",
      year: "numeric",
      hour: "2-digit",
      minute: "2-digit",
    })
  } catch {
    return "—"
  }
}

export default function PendingListPage() {
  const navigate = useNavigate()
  const user = useAuthStore((s) => s.user)

  const savedState = useMemo(() => {
    try {
      return JSON.parse(sessionStorage.getItem(STATE_KEY) || "{}")
    } catch {
      return {}
    }
  }, [])

  const [activeTab, setActiveTab] = useState(savedState.activeTab || "PROCESSING")
  const [searchQuery, setSearchQuery] = useState(savedState.searchQuery || "")
  const [appliedSearch, setAppliedSearch] = useState(savedState.searchQuery || "")
  const [semesterFilter, setSemesterFilter] = useState(savedState.semesterFilter || "ALL")
  const [statusFilter, setStatusFilter] = useState(savedState.statusFilter || "ALL")
  const [page, setPage] = useState(savedState.page || 1)
  const [pageSize, setPageSize] = useState(savedState.pageSize || 10)

  const [rows, setRows] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState("")
  const [selectedIds, setSelectedIds] = useState([])

  // Bulk modals
  const [bulkCancelOpen, setBulkCancelOpen] = useState(false)
  const [bulkCancelTargets, setBulkCancelTargets] = useState([])
  const [bulkSubmitOpen, setBulkSubmitOpen] = useState(false)
  const [bulkSubmitCheckList, setBulkSubmitCheckList] = useState([])
  const [bulkSubmitChecking, setBulkSubmitChecking] = useState(false)
  const [bulkProcessing, setBulkProcessing] = useState(false)
  const [bulkResults, setBulkResults] = useState(null)

  useEffect(() => {
    try {
      sessionStorage.setItem(
        STATE_KEY,
        JSON.stringify({
          activeTab,
          searchQuery: appliedSearch,
          semesterFilter,
          statusFilter,
          page,
          pageSize,
        })
      )
    } catch {}
  }, [activeTab, appliedSearch, semesterFilter, statusFilter, page, pageSize])

  const loadList = useCallback(async () => {
    setLoading(true)
    setError("")
    try {
      const data = await submissionService.getHistory()
      setRows(Array.isArray(data) ? data : [])
    } catch (err) {
      setError(err.message || "Không thể tải danh sách phiếu chờ xử lý.")
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    loadList()
  }, [loadList])

  const processingRows = useMemo(
    () => rows.filter((r) => r.status === "DRAFT" || r.status === "REJECTED"),
    [rows]
  )
  const waitingRows = useMemo(
    () => rows.filter((r) => r.status === "SUBMITTED" || r.status === "CLASS_APPROVED"),
    [rows]
  )

  const tabBaseRows = activeTab === "PROCESSING" ? processingRows : waitingRows

  const semesterOptions = useMemo(() => {
    const map = new Map()
    rows.forEach((r) => {
      if (r.semesterId && r.semesterName) {
        map.set(String(r.semesterId), r.semesterName)
      }
    })
    return Array.from(map.entries())
  }, [rows])

  const filteredRows = useMemo(() => {
    const kw = appliedSearch.trim().toLowerCase()
    return tabBaseRows.filter((r) => {
      if (semesterFilter !== "ALL" && String(r.semesterId) !== semesterFilter) {
        return false
      }
      if (statusFilter !== "ALL" && r.status !== statusFilter) {
        return false
      }
      if (kw) {
        const hay = `${r.semesterName || ""} ${r.academicYear || ""} ${r.formName || ""} ${r.versionNo || ""} ${r.rejectReason || ""}`.toLowerCase()
        if (!hay.includes(kw)) return false
      }
      return true
    })
  }, [tabBaseRows, semesterFilter, statusFilter, appliedSearch])

  const pagedRows = useMemo(() => {
    const start = (page - 1) * pageSize
    return filteredRows.slice(start, start + pageSize)
  }, [filteredRows, page, pageSize])

  const hasActiveFilter =
    appliedSearch.trim() !== "" || semesterFilter !== "ALL" || statusFilter !== "ALL"

  const resetFilters = () => {
    setSearchQuery("")
    setAppliedSearch("")
    setSemesterFilter("ALL")
    setStatusFilter("ALL")
    setPage(1)
  }

  const toggleSelect = (id) => {
    setSelectedIds((prev) =>
      prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]
    )
  }

  const pageRowIds = pagedRows.map((r) => r.id)
  const allPageSelected =
    pageRowIds.length > 0 && pageRowIds.every((id) => selectedIds.includes(id))

  const toggleSelectPage = () => {
    if (allPageSelected) {
      setSelectedIds((prev) => prev.filter((id) => !pageRowIds.includes(id)))
    } else {
      setSelectedIds((prev) => Array.from(new Set([...prev, ...pageRowIds])))
    }
  }

  // Open bulk submit modal and validate each selected form (UC-STU-07 4a)
  const handleOpenBulkSubmit = async (targetIds) => {
    const sig =
      user?.signatureSpecimenUrl ||
      (user?.id ? localStorage.getItem(`user_signature_${user.id}`) : null)
    if (!sig) {
      toast.error("ERR-015: Bạn chưa đăng ký ảnh chữ ký. Vui lòng đăng ký tại \"Chữ ký của tôi\".")
      navigate("/student/signature")
      return
    }

    const targets = processingRows.filter((r) => targetIds.includes(r.id))
    if (targets.length === 0) return

    setBulkResults(null)
    setBulkSubmitOpen(true)
    setBulkSubmitChecking(true)
    try {
      const checked = await Promise.all(
        targets.map(async (item) => {
          try {
            const detail = await submissionService.getMyFormById(item.id)
            const reasons = []
            if (detail?.isReadOnly) {
              reasons.push(detail.readOnlyReason || "Phiếu đang bị khóa hoặc hết hạn nộp")
            }
            const missingProofs = (detail?.details || []).filter(
              (d) =>
                d.requiresProof &&
                Number(d.studentScore || 0) > 0 &&
                (!d.proofUrl || String(d.proofUrl).trim() === "")
            )
            if (missingProofs.length > 0) {
              reasons.push(`Thiếu minh chứng ở ${missingProofs.length} tiêu chí`)
            }
            if (Number(detail?.studentTotal || 0) > 100) {
              reasons.push("Tổng điểm vượt quá 100")
            }
            return {
              ...item,
              valid: reasons.length === 0,
              selected: reasons.length === 0,
              invalidReason: reasons.join("; "),
            }
          } catch (e) {
            return {
              ...item,
              valid: false,
              selected: false,
              invalidReason: e.message || "Không kiểm tra được chi tiết phiếu",
            }
          }
        })
      )
      setBulkSubmitCheckList(checked)
    } finally {
      setBulkSubmitChecking(false)
    }
  }

  const handleConfirmBulkSubmit = async () => {
    const sig =
      user?.signatureSpecimenUrl ||
      (user?.id ? localStorage.getItem(`user_signature_${user.id}`) : null)
    const validTargets = bulkSubmitCheckList.filter((x) => x.valid && x.selected)
    if (validTargets.length === 0) {
      toast.error("Không có phiếu hợp lệ nào được chọn.")
      return
    }

    setBulkProcessing(true)
    const results = []
    for (const item of validTargets) {
      try {
        await submissionService.submitAndSign({
          semesterId: item.semesterId,
          signatureBase64: sig,
        })
        results.push({ id: item.id, name: item.semesterName, success: true })
      } catch (err) {
        results.push({
          id: item.id,
          name: item.semesterName,
          success: false,
          message: err.message || "Lỗi khi nộp phiếu",
        })
      }
    }
    setBulkProcessing(false)
    setBulkResults(results)
    setSelectedIds([])
    await loadList()
  }

  const handleConfirmBulkCancel = async () => {
    setBulkProcessing(true)
    let okCount = 0
    for (const item of bulkCancelTargets) {
      try {
        await submissionService.cancelDraft(item.semesterId)
        okCount++
      } catch (err) {
        toast.error(`Không hủy được phiếu ${item.semesterName}: ${err.message}`)
      }
    }
    setBulkProcessing(false)
    setBulkCancelOpen(false)
    setBulkCancelTargets([])
    setSelectedIds([])
    if (okCount > 0) {
      toast.success(`Đã hủy ${okCount} phiếu nháp thành công.`)
    }
    await loadList()
  }

  const columns = useMemo(() => {
    const baseCols = []

    if (activeTab === "PROCESSING") {
      baseCols.push({
        key: "select",
        title: (
          <input
            type="checkbox"
            checked={allPageSelected}
            onChange={toggleSelectPage}
            aria-label="Chọn tất cả trang"
            className="accent-brand cursor-pointer"
          />
        ),
        render: (r) => (
          <input
            type="checkbox"
            checked={selectedIds.includes(r.id)}
            onChange={(e) => {
              e.stopPropagation()
              toggleSelect(r.id)
            }}
            aria-label={`Chọn phiếu ${r.semesterName}`}
            className="accent-brand cursor-pointer"
          />
        ),
      })
    }

    baseCols.push(
      {
        key: "stt",
        title: "STT",
        render: (_, i) => (
          <span className="font-mono text-slate-600">
            {(page - 1) * pageSize + i + 1}
          </span>
        ),
      },
      {
        key: "semesterName",
        title: "Học kỳ",
        render: (r) => (
          <div>
            <span className="font-semibold text-slate-900">
              {r.semesterName || "Học kỳ"}
            </span>
            {r.academicYear && (
              <span className="block text-xs text-slate-500">{r.academicYear}</span>
            )}
          </div>
        ),
      },
      {
        key: "versionNo",
        title: "Phiên bản biểu mẫu",
        render: (r) => (
          <span className="text-xs font-medium text-slate-700">
            {r.formName ? `${r.formName} (${r.versionNo || "v1.0"})` : r.versionNo || "DRL-2026"}
          </span>
        ),
      },
      {
        key: "score",
        title: "Tổng điểm tự chấm",
        render: (r) => (
          <span className="font-mono font-bold text-slate-800">
            {r.studentTotal != null && (Number(r.studentTotal) > 0 || r.status !== "DRAFT")
              ? `${r.studentTotal}đ`
              : "—"}
          </span>
        ),
      },
      {
        key: "status",
        title: "Trạng thái",
        render: (r) => <StatusTag status={r.status} />,
      }
    )

    if (activeTab === "PROCESSING") {
      baseCols.push(
        {
          key: "rejectReason",
          title: "Lý do trả",
          render: (r) =>
            r.status === "REJECTED" && r.rejectReason ? (
              <span
                className="block max-w-[220px] truncate text-xs text-rose-700 font-medium"
                title={`${r.rejectedBy ? `Người trả: ${r.rejectedBy} — ` : ""}${r.rejectReason}`}
              >
                {r.rejectReason}
              </span>
            ) : (
              <span className="text-slate-400">—</span>
            ),
        },
        {
          key: "updatedAt",
          title: "Cập nhật lần cuối",
          render: (r) => (
            <span className="text-xs text-slate-600">
              {formatDateTime(r.updatedAt || r.createdAt)}
            </span>
          ),
        }
      )
    } else {
      baseCols.push(
        {
          key: "waitingFor",
          title: "Đang chờ ai",
          render: (r) => (
            <span className="inline-flex items-center gap-1 rounded-full bg-amber-50 px-2.5 py-0.5 text-xs font-medium text-amber-800 border border-amber-200">
              <Clock className="size-3" />
              {r.waitingFor || (r.status === "CLASS_APPROVED" ? "Trưởng khoa" : "Lớp trưởng / Lớp phó")}
            </span>
          ),
        },
        {
          key: "submittedAt",
          title: "Ngày gửi",
          render: (r) => (
            <span className="text-xs text-slate-600">
              {formatDateTime(r.submittedAt || r.updatedAt || r.createdAt)}
            </span>
          ),
        }
      )
    }

    baseCols.push({
      key: "action",
      title: "Thao tác",
      render: (r) => (
        <div className="flex items-center gap-1">
          <ActionViewButton
            label="Xem chi tiết phiếu"
            onClick={() => navigate(`/student/submissions/${r.id}`)}
          />
          {activeTab === "PROCESSING" && (
            <>
              <ActionEditButton
                label="Sửa phiếu"
                onClick={() => navigate(`/student/compose/${r.id}`)}
              />
              <IconButton
                label="Đẩy duyệt"
                onClick={() => handleOpenBulkSubmit([r.id])}
                className="text-brand hover:bg-brand-soft"
              >
                <Send className="size-4" />
              </IconButton>
              <IconButton
                label="Hủy phiếu nháp"
                onClick={() => {
                  setBulkCancelTargets([r])
                  setBulkCancelOpen(true)
                }}
                className="text-rose-600 hover:bg-rose-50"
              >
                <Trash2 className="size-4" />
              </IconButton>
            </>
          )}
        </div>
      ),
    })

    return baseCols
  }, [activeTab, allPageSelected, selectedIds, page, pageSize])

  return (
    <>
      <div className="flex flex-wrap items-center justify-between gap-3 mb-2">
        <PageTitle
          title="Danh sách chờ xử lý"
          description="Theo dõi phiếu đang soạn, bị trả lại và đang chờ các cấp duyệt."
        />
        <Button variant="secondary" onClick={loadList} loading={loading}>
          <RefreshCw className="size-4" />
          Làm mới
        </Button>
      </div>

      <div className="mb-4 flex flex-wrap items-center justify-between gap-2 border-b border-line">
        <div className="flex gap-1">
          <button
            type="button"
            onClick={() => {
              setActiveTab("PROCESSING")
              setStatusFilter("ALL")
              setSelectedIds([])
              setPage(1)
            }}
            className={`px-4 py-3 text-sm font-medium transition cursor-pointer ${
              activeTab === "PROCESSING"
                ? "border-b-2 border-brand text-brand"
                : "text-muted hover:text-ink"
            }`}
          >
            1. Đang xử lý
            <span className="ml-1.5 rounded-full bg-amber-100 text-amber-800 px-2 py-0.5 text-xs font-bold">
              {processingRows.length}
            </span>
          </button>
          <button
            type="button"
            onClick={() => {
              setActiveTab("WAITING")
              setStatusFilter("ALL")
              setSelectedIds([])
              setPage(1)
            }}
            className={`px-4 py-3 text-sm font-medium transition cursor-pointer ${
              activeTab === "WAITING"
                ? "border-b-2 border-brand text-brand"
                : "text-muted hover:text-ink"
            }`}
          >
            2. Đang chờ duyệt
            <span className="ml-1.5 rounded-full bg-blue-100 text-blue-800 px-2 py-0.5 text-xs font-bold">
              {waitingRows.length}
            </span>
          </button>
        </div>

        {activeTab === "PROCESSING" && selectedIds.length > 0 && (
          <div className="flex items-center gap-2 pb-2">
            <span className="text-xs font-semibold text-slate-600">
              Đã chọn {selectedIds.length} phiếu
            </span>
            <Button
              variant="danger"
              onClick={() => {
                setBulkCancelTargets(processingRows.filter((r) => selectedIds.includes(r.id)))
                setBulkCancelOpen(true)
              }}
            >
              <Trash2 className="size-4" />
              Hủy đã chọn
            </Button>
            <Button
              variant="primary"
              onClick={() => handleOpenBulkSubmit(selectedIds)}
            >
              <Send className="size-4" />
              Đẩy duyệt hàng loạt
            </Button>
          </div>
        )}
      </div>

      <FilterBar
        searchPlaceholder="Tìm kiếm theo học kỳ, phiên bản biểu mẫu, lý do trả..."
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
          label="Học kỳ"
          value={semesterFilter}
          onChange={(e) => {
            setSemesterFilter(e.target.value)
            setPage(1)
          }}
        >
          <option value="ALL">Tất cả học kỳ</option>
          {semesterOptions.map(([id, name]) => (
            <option key={id} value={id}>
              {name}
            </option>
          ))}
        </Select>
        <Select
          label="Trạng thái"
          value={statusFilter}
          onChange={(e) => {
            setStatusFilter(e.target.value)
            setPage(1)
          }}
        >
          <option value="ALL">Tất cả trạng thái</option>
          {activeTab === "PROCESSING" ? (
            <>
              <option value="DRAFT">Soạn thảo</option>
              <option value="REJECTED">Đã chuyển trả</option>
            </>
          ) : (
            <>
              <option value="SUBMITTED">Chờ lớp duyệt</option>
              <option value="CLASS_APPROVED">Chờ khoa duyệt</option>
            </>
          )}
        </Select>
      </FilterBar>

      {loading ? (
        <Card className="flex flex-col items-center justify-center p-12 text-slate-500">
          <Loader2 className="size-8 animate-spin text-brand mb-3" />
          <p className="text-sm">Đang tải danh sách phiếu...</p>
        </Card>
      ) : error ? (
        <Card className="flex flex-col items-center justify-center p-12 text-center">
          <AlertCircle className="size-10 text-rose-500 mb-3" />
          <h3 className="text-base font-semibold text-slate-800">Không thể tải dữ liệu</h3>
          <p className="mt-1 text-sm text-slate-500">{error}</p>
          <Button variant="primary" className="mt-4" onClick={loadList}>
            <RefreshCw className="size-4" />
            Thử lại
          </Button>
        </Card>
      ) : tabBaseRows.length === 0 ? (
        <Card className="flex flex-col items-center justify-center p-12 text-center">
          <Inbox className="size-12 text-slate-300 mb-3" />
          <h3 className="text-base font-semibold text-slate-800">Chưa có dữ liệu</h3>
          <p className="mt-1 text-sm text-slate-500">
            {activeTab === "PROCESSING"
              ? "Bạn chưa có phiếu nào đang soạn hoặc bị chuyển trả."
              : "Bạn chưa có phiếu nào đang chờ duyệt."}
          </p>
          {activeTab === "PROCESSING" && (
            <Button
              variant="primary"
              className="mt-4"
              onClick={() => navigate("/student/compose")}
            >
              Soạn thảo phiếu mới
            </Button>
          )}
        </Card>
      ) : filteredRows.length === 0 && hasActiveFilter ? (
        <Card className="flex flex-col items-center justify-center p-12 text-center">
          <Search className="size-12 text-slate-300 mb-3" />
          <h3 className="text-base font-semibold text-slate-800">Không có kết quả lọc</h3>
          <p className="mt-1 text-sm text-slate-500">
            Không tìm thấy phiếu phù hợp với điều kiện lọc hiện tại.
          </p>
          <Button variant="secondary" className="mt-4" onClick={resetFilters}>
            Xóa bộ lọc
          </Button>
        </Card>
      ) : (
        <>
          <Table rows={pagedRows} columns={columns} />
          <Pagination
            currentPage={page}
            pageSize={pageSize}
            totalItems={filteredRows.length}
            onPageChange={setPage}
            onPageSizeChange={setPageSize}
            className="mt-4 rounded-xl border border-line"
          />
        </>
      )}

      {/* Modal Hủy hàng loạt / đơn lẻ */}
      <Modal
        open={bulkCancelOpen}
        title="Xác nhận hủy phiếu nháp"
        onClose={() => !bulkProcessing && setBulkCancelOpen(false)}
        footer={
          <div className="flex justify-end gap-2">
            <Button variant="secondary" disabled={bulkProcessing} onClick={() => setBulkCancelOpen(false)}>
              Đóng
            </Button>
            <Button variant="danger" loading={bulkProcessing} onClick={handleConfirmBulkCancel}>
              <Trash2 className="size-4" />
              Xác nhận hủy ({bulkCancelTargets.length})
            </Button>
          </div>
        }
      >
        <p className="text-sm text-slate-600">
          Bạn sắp xóa vĩnh viễn <b>{bulkCancelTargets.length}</b> phiếu nháp cùng toàn bộ minh chứng đính kèm. Hành động này không thể khôi phục.
        </p>
      </Modal>

      {/* Modal Đẩy duyệt hàng loạt (UC-STU-07 4a) */}
      <Modal
        open={bulkSubmitOpen}
        wide
        title="Ký và đẩy duyệt hàng loạt"
        onClose={() => !bulkProcessing && setBulkSubmitOpen(false)}
        footer={
          bulkResults ? (
            <Button variant="primary" onClick={() => setBulkSubmitOpen(false)}>
              Đóng
            </Button>
          ) : (
            <div className="flex justify-end gap-2">
              <Button variant="secondary" disabled={bulkProcessing} onClick={() => setBulkSubmitOpen(false)}>
                Hủy
              </Button>
              <Button
                variant="primary"
                loading={bulkProcessing}
                disabled={bulkSubmitChecking || bulkSubmitCheckList.filter((x) => x.valid && x.selected).length === 0}
                onClick={handleConfirmBulkSubmit}
              >
                <Send className="size-4" />
                Ký và gửi ({bulkSubmitCheckList.filter((x) => x.valid && x.selected).length})
              </Button>
            </div>
          )
        }
      >
        {bulkSubmitChecking ? (
          <div className="flex items-center justify-center py-8 gap-2 text-sm text-slate-500">
            <Loader2 className="size-5 animate-spin text-brand" />
            <span>Đang kiểm tra điều kiện hợp lệ của các phiếu...</span>
          </div>
        ) : bulkResults ? (
          <div className="space-y-2">
            {bulkResults.map((res) => (
              <div
                key={res.id}
                className={`flex items-center justify-between rounded-lg border p-3 text-xs ${
                  res.success ? "border-emerald-200 bg-emerald-50 text-emerald-800" : "border-rose-200 bg-rose-50 text-rose-800"
                }`}
              >
                <span className="font-semibold">{res.name}</span>
                <span>{res.success ? "Đã ký và gửi duyệt thành công" : res.message}</span>
              </div>
            ))}
          </div>
        ) : (
          <div className="space-y-2">
            {bulkSubmitCheckList.map((item) => (
              <div
                key={item.id}
                className={`flex items-center justify-between rounded-lg border p-3 text-xs ${
                  item.valid ? "border-slate-200 bg-white" : "border-rose-200 bg-rose-50/70"
                }`}
              >
                <div className="flex items-center gap-2.5">
                  <input
                    type="checkbox"
                    disabled={!item.valid}
                    checked={item.selected}
                    onChange={() =>
                      setBulkSubmitCheckList((prev) =>
                        prev.map((x) => (x.id === item.id ? { ...x, selected: !x.selected } : x))
                      )
                    }
                    className="accent-brand"
                  />
                  <div>
                    <p className="font-semibold text-slate-800">
                      {item.semesterName} — {item.studentTotal ?? 0}đ
                    </p>
                    {!item.valid && (
                      <p className="text-rose-700 mt-0.5">{item.invalidReason}</p>
                    )}
                  </div>
                </div>
                <span className={`font-semibold ${item.valid ? "text-emerald-700" : "text-rose-700"}`}>
                  {item.valid ? "Hợp lệ" : "Không hợp lệ (tự bỏ chọn)"}
                </span>
              </div>
            ))}
          </div>
        )}
      </Modal>
    </>
  )
}
