export interface SourceReference {
  documentId: number | null;
  documentName: string;
  chunkIndex: number | null;
  excerpt: string;
}

export interface AskRequest {
  question: string;
  conversationId?: number | null;
}

export interface AskResponse {
  conversationId: number;
  answer: string;
  sources: SourceReference[];
}

export interface ChatMessage {
  role: 'user' | 'assistant';
  text: string;
  sources?: SourceReference[];
  pending?: boolean;
}

export interface ConversationSummary {
  id: number;
  title: string;
  createdAt: string;
  updatedAt: string;
}

export interface BackendChatMessage {
  role: 'USER' | 'ASSISTANT';
  content: string;
  sources: SourceReference[];
  createdAt: string;
}

export interface ConversationDetail {
  id: number;
  title: string;
  messages: BackendChatMessage[];
}
