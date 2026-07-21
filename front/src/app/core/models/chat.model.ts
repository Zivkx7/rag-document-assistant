export interface SourceReference {
  documentId: number | null;
  documentName: string;
  chunkIndex: number | null;
  excerpt: string;
}

export interface AskRequest {
  question: string;
}

export interface AskResponse {
  answer: string;
  sources: SourceReference[];
}

export interface ChatMessage {
  role: 'user' | 'assistant';
  text: string;
  sources?: SourceReference[];
  pending?: boolean;
}
