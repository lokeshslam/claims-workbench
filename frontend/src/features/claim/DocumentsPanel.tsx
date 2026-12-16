import { Alert, Badge, Button, FileInput, Group, Loader, Modal, Select, Stack, Table, Text } from '@mantine/core'
import { useState } from 'react'
import { formatDateTime, formatFileSize } from '../../shared/format'
import { documentCategoryLabel, type DocumentCategory } from '../../shared/labels'
import { Panel } from '../../shared/Panel'
import { downloadDocument, useDeleteDocument, useDocuments, useUploadDocument, type ClaimDocument } from './api'

/** Supporting documents (basic depth, ADR 0001): upload, list, download and delete. */
export function DocumentsPanel({ claimId }: { claimId: number }) {
  const documents = useDocuments(claimId)
  const upload = useUploadDocument(claimId)
  const remove = useDeleteDocument(claimId)
  const [file, setFile] = useState<File | null>(null)
  const [category, setCategory] = useState<DocumentCategory | null>(null)
  const [confirming, setConfirming] = useState<ClaimDocument | null>(null)
  const [downloadError, setDownloadError] = useState<string | null>(null)

  const download = (doc: ClaimDocument) => {
    setDownloadError(null)
    downloadDocument(doc).catch((error: Error) => setDownloadError(error.message))
  }

  return (
    <Panel title="Documents">
      <Stack>
        {documents.isPending && <Loader size="sm" aria-label="Loading documents" />}
        {documents.isError && (
          <Alert color="red" variant="light" title="Couldn't load documents">
            <Button size="xs" variant="light" onClick={() => void documents.refetch()}>
              Retry
            </Button>
          </Alert>
        )}
        {documents.isSuccess && documents.data.length === 0 && (
          <Text size="sm" c="dimmed">
            No documents yet
          </Text>
        )}
        {documents.isSuccess && documents.data.length > 0 && (
          <Table>
            <Table.Tbody>
              {documents.data.map((doc) => (
                <Table.Tr key={doc.id}>
                  <Table.Td>{doc.fileName}</Table.Td>
                  <Table.Td>
                    <Badge variant="light" color="gray">
                      {documentCategoryLabel[doc.category]}
                    </Badge>
                  </Table.Td>
                  <Table.Td>{formatFileSize(doc.sizeBytes)}</Table.Td>
                  <Table.Td>
                    <Text size="xs" c="dimmed">
                      {doc.uploadedBy.name} · {formatDateTime(doc.uploadedAt)}
                    </Text>
                  </Table.Td>
                  <Table.Td>
                    <Group gap="xs" justify="flex-end">
                      <Button size="compact-xs" variant="light" aria-label={`Download ${doc.fileName}`} onClick={() => download(doc)}>
                        Download
                      </Button>
                      <Button
                        size="compact-xs"
                        variant="subtle"
                        color="red"
                        aria-label={`Delete ${doc.fileName}`}
                        onClick={() => setConfirming(doc)}
                      >
                        Delete
                      </Button>
                    </Group>
                  </Table.Td>
                </Table.Tr>
              ))}
            </Table.Tbody>
          </Table>
        )}
        {downloadError && (
          <Alert color="red" variant="light" title="Couldn't download">
            {downloadError}
          </Alert>
        )}

        <Group align="flex-end">
          <FileInput
            label="File"
            placeholder="PDF, JPEG or PNG, up to 10 MB"
            accept="application/pdf,image/jpeg,image/png"
            value={file}
            onChange={setFile}
            clearable
            w={260}
          />
          <Select
            label="Category"
            data={Object.entries(documentCategoryLabel).map(([value, label]) => ({ value, label }))}
            value={category}
            onChange={(value) => setCategory(value as DocumentCategory | null)}
            w={180}
          />
          <Button
            disabled={file === null || category === null}
            loading={upload.isPending}
            onClick={() => {
              if (file === null || category === null) return
              upload.mutate(
                { file, category },
                {
                  onSuccess: () => {
                    setFile(null)
                    setCategory(null)
                  },
                },
              )
            }}
          >
            Upload
          </Button>
        </Group>
        {upload.isError && (
          <Alert color="red" variant="light" title="Upload refused">
            {upload.error.message}
          </Alert>
        )}
      </Stack>

      {confirming && (
        <Modal opened onClose={() => setConfirming(null)} title="Delete document">
          <Stack>
            <Text size="sm">Delete {confirming.fileName}? This can&apos;t be undone.</Text>
            {remove.isError && (
              <Alert color="red" variant="light">
                {remove.error.message}
              </Alert>
            )}
            <Group justify="flex-end">
              <Button variant="default" onClick={() => setConfirming(null)}>
                Cancel
              </Button>
              <Button
                color="red"
                loading={remove.isPending}
                onClick={() => remove.mutate(confirming.id, { onSuccess: () => setConfirming(null) })}
              >
                Delete
              </Button>
            </Group>
          </Stack>
        </Modal>
      )}
    </Panel>
  )
}
