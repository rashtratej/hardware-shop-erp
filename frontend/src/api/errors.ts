
import axios from 'axios'

interface ApiErrorResponse {
    message?: string
    errors?: Record<string, string>
}

const humanizeFieldName = (field: string): string => {
    return field
        .replace(/\[(\d+)\]/g, ' item $1')
        .replace(/\./g, ' ')
        .replace(/([a-z])([A-Z])/g, '$1 $2')
        .replace(/_/g, ' ')
        .replace(/\b\w/g, (character) => character.toUpperCase())
}

export function getApiErrorMessage(
    error: unknown,
    fallback = 'Request failed. Please review your entries and try again.',
): string {
    if (axios.isAxiosError<ApiErrorResponse>(error)) {
        const data = error.response?.data

        const message =
            data?.message ||
            (error.response
                ? `The server rejected the request (${error.response.status}).`
                : 'Unable to reach the server. Check your connection and try again.')

        const details = Object.entries(data?.errors ?? {})
            .filter(([, value]) => Boolean(value))
            .map(([field, value]) => `${humanizeFieldName(field)}: ${value}`)

        if (details.length > 0) {
            return `${message}\n${details.map((detail) => `• ${detail}`).join('\n')}`
        }

        return message
    }

    if (error instanceof Error && error.message) {
        return error.message
    }

    return fallback
}
