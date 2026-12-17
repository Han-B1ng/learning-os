import { apiClient } from './client'

export interface OpenApiParameter {
  name: string
  in: 'path' | 'query' | 'header' | 'cookie' | string
  required?: boolean
  description?: string
  schema?: OpenApiSchema
}

export interface OpenApiSchema {
  type?: string
  format?: string
  description?: string
  enum?: string[]
  $ref?: string
  items?: OpenApiSchema
  properties?: Record<string, OpenApiSchema>
  required?: string[]
  additionalProperties?: boolean | OpenApiSchema
}

export interface OpenApiOperation {
  tags?: string[]
  summary?: string
  description?: string
  operationId?: string
  parameters?: OpenApiParameter[]
  requestBody?: {
    required?: boolean
    description?: string
    content?: Record<string, { schema?: OpenApiSchema }>
  }
  responses?: Record<
    string,
    {
      description?: string
      content?: Record<string, { schema?: OpenApiSchema }>
    }
  >
}

export interface OpenApiDocument {
  openapi: string
  info: {
    title: string
    version: string
    description?: string
  }
  paths: Record<string, Record<string, OpenApiOperation>>
  components?: {
    schemas?: Record<string, OpenApiSchema>
  }
}

let cachedDocument: OpenApiDocument | null = null
let inflightRequest: Promise<OpenApiDocument> | null = null

export function getCachedPublicOpenApi(): OpenApiDocument | null {
  return cachedDocument
}

export function clearPublicOpenApiCache(): void {
  cachedDocument = null
  inflightRequest = null
}

export async function fetchPublicOpenApi(options?: { force?: boolean }): Promise<OpenApiDocument> {
  if (!options?.force && cachedDocument) {
    return cachedDocument
  }
  if (!options?.force && inflightRequest) {
    return inflightRequest
  }

  const request = apiClient
    .get<OpenApiDocument>('/api/v1/openapi.json')
    .then(({ data }) => {
      if (!data || typeof data !== 'object' || !data.paths) {
        throw new Error('OpenAPI 接口文档格式无效。')
      }
      cachedDocument = data
      return data
    })
    .finally(() => {
      if (inflightRequest === request) {
        inflightRequest = null
      }
    })

  inflightRequest = request
  return request
}
