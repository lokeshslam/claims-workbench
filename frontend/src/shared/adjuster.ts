import { useSyncExternalStore } from 'react'

const STORAGE_KEY = 'workbench.adjusterId'
const listeners = new Set<() => void>()

/** The adjuster chosen in the "Working as" picker, or null before anyone is chosen. */
export function getStoredAdjusterId(): number | null {
  const id = Number(localStorage.getItem(STORAGE_KEY))
  return Number.isInteger(id) && id > 0 ? id : null
}

export function setStoredAdjusterId(id: number): void {
  localStorage.setItem(STORAGE_KEY, String(id))
  listeners.forEach((listener) => listener())
}

function subscribe(listener: () => void) {
  listeners.add(listener)
  return () => listeners.delete(listener)
}

/** The current adjuster and a setter. Kept in localStorage so it survives reloads; sent as X-Adjuster-Id. */
export function useCurrentAdjuster(): [number | null, (id: number) => void] {
  const id = useSyncExternalStore(subscribe, getStoredAdjusterId)
  return [id, setStoredAdjusterId]
}
