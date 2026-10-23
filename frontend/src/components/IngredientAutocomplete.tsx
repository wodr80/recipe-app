import { useEffect, useRef, useState } from 'react'
import { api } from '../lib/api'
import type { AutocompleteItem, IngredientMasterDetail } from '../lib/types'

interface Props {
  onSelect: (item: AutocompleteItem, detail: IngredientMasterDetail) => void
  placeholder?: string
}

/**
 * 재료 자동완성.
 * - 입력 후 250ms 디바운스로 GET /ingredients?q= 를 호출한다.
 * - 별칭으로 매칭된 항목은 어떤 이름으로 저장되는지 항목 아래에 안내한다.
 * - 선택 시 GET /ingredients/{id} 상세를 받아 onSelect로 넘기고 입력을 비운다.
 */
export default function IngredientAutocomplete({ onSelect, placeholder }: Props) {
  const [query, setQuery] = useState('')
  const [items, setItems] = useState<AutocompleteItem[]>([])
  const [open, setOpen] = useState(false)
  const [searched, setSearched] = useState(false)
  const [selecting, setSelecting] = useState(false)
  const [selectError, setSelectError] = useState<string | null>(null)
  const rootRef = useRef<HTMLDivElement>(null)
  const debounceRef = useRef<number | null>(null)
  const seqRef = useRef(0)

  // 바깥 클릭 시 드롭다운을 닫는다.
  useEffect(() => {
    const handler = (ev: MouseEvent) => {
      if (rootRef.current && !rootRef.current.contains(ev.target as Node)) {
        setOpen(false)
      }
    }
    document.addEventListener('mousedown', handler)
    return () => document.removeEventListener('mousedown', handler)
  }, [])

  useEffect(() => {
    if (debounceRef.current) window.clearTimeout(debounceRef.current)
    const q = query.trim()
    if (!q) {
      seqRef.current += 1
      setItems([])
      setOpen(false)
      setSearched(false)
      return
    }
    debounceRef.current = window.setTimeout(() => {
      const seq = ++seqRef.current
      void (async () => {
        try {
          const res = await api.get<AutocompleteItem[]>(`/ingredients?q=${encodeURIComponent(q)}`)
          if (seq !== seqRef.current) return
          setItems(res)
          setSearched(true)
          setOpen(true)
        } catch {
          if (seq !== seqRef.current) return
          setItems([])
          setSearched(true)
          setOpen(true)
        }
      })()
    }, 250)
    return () => {
      if (debounceRef.current) window.clearTimeout(debounceRef.current)
    }
  }, [query])

  async function handleSelect(item: AutocompleteItem) {
    if (selecting) return
    setSelecting(true)
    setSelectError(null)
    try {
      const detail = await api.get<IngredientMasterDetail>(`/ingredients/${item.id}`)
      onSelect(item, detail)
      setQuery('')
      setItems([])
      setOpen(false)
      setSearched(false)
    } catch {
      // 상세 조회가 실패하면 선택을 확정하지 않고 다시 시도할 수 있게 둔다.
      setSelectError('재료 정보를 불러오지 못했습니다. 다시 시도해 주세요.')
    } finally {
      setSelecting(false)
    }
  }

  return (
    <div className="autocomplete" ref={rootRef}>
      <input
        type="search"
        value={query}
        placeholder={placeholder ?? '재료 이름으로 검색'}
        onChange={(e) => setQuery(e.target.value)}
        onFocus={() => {
          if (items.length > 0 || searched) setOpen(true)
        }}
        aria-label="재료 검색"
      />
      {open && query.trim() && (
        <div className="autocomplete-list">
          {items.map((item) => (
            <button
              type="button"
              key={item.id}
              className="autocomplete-item"
              disabled={selecting}
              onClick={() => void handleSelect(item)}
            >
              {item.name}
              {item.matchedBy === 'ALIAS' && item.matchedAlias && (
                <span className="alias-note">{`"${item.matchedAlias}" → ${item.name}으로 저장됩니다`}</span>
              )}
            </button>
          ))}
          {items.length === 0 && searched && (
            <div className="autocomplete-item" aria-disabled="true">
              검색 결과가 없습니다
            </div>
          )}
        </div>
      )}
      {selectError && <p className="field-error">{selectError}</p>}
    </div>
  )
}
