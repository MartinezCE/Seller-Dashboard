import axios from 'axios'

/**
 * Extracts the HTTP status code from an unknown error, using
 * axios.isAxiosError for a safe runtime check instead of a manual cast.
 * Returns undefined when the error is not an AxiosError or has no response.
 */
export function getHttpStatus(error: unknown): number | undefined {
  if (axios.isAxiosError(error)) {
    return error.response?.status
  }
  return undefined
}
