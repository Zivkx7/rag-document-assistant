import { Component, ElementRef, OnInit, ViewChild, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { ChatService } from '../../core/services/chat.service';
import { ChatMessage, ConversationSummary } from '../../core/models/chat.model';
import { ErrorResponse } from '../../core/models/error-response.model';

@Component({
  selector: 'app-chat',
  imports: [FormsModule],
  templateUrl: './chat.html',
  styleUrl: './chat.css',
})
export class Chat implements OnInit {
  private readonly chatService = inject(ChatService);

  @ViewChild('scrollAnchor') private scrollAnchor?: ElementRef<HTMLDivElement>;

  readonly questionText = signal('');
  readonly messages = signal<ChatMessage[]>([]);
  readonly loading = signal(false);

  readonly conversations = signal<ConversationSummary[]>([]);
  readonly conversationsLoading = signal(false);
  readonly currentConversationId = signal<number | null>(null);
  readonly loadingConversation = signal(false);

  ngOnInit(): void {
    this.refreshConversations();
  }

  refreshConversations(): void {
    this.conversationsLoading.set(true);
    this.chatService.listConversations().subscribe({
      next: (conversations) => {
        this.conversations.set(conversations);
        this.conversationsLoading.set(false);
      },
      error: () => this.conversationsLoading.set(false),
    });
  }

  newChat(): void {
    this.currentConversationId.set(null);
    this.messages.set([]);
    this.questionText.set('');
  }

  openConversation(id: number): void {
    if (id === this.currentConversationId()) {
      return;
    }

    this.loadingConversation.set(true);
    this.chatService.getConversation(id).subscribe({
      next: (detail) => {
        this.currentConversationId.set(detail.id);
        this.messages.set(
          detail.messages.map((m) => ({
            role: m.role === 'USER' ? 'user' : 'assistant',
            text: m.content,
            sources: m.sources,
          }))
        );
        this.loadingConversation.set(false);
        this.scrollToBottom();
      },
      error: () => this.loadingConversation.set(false),
    });
  }

  deleteConversation(id: number, event: Event): void {
    event.stopPropagation();
    if (!confirm('Obrisati ovaj razgovor?')) {
      return;
    }

    this.chatService.deleteConversation(id).subscribe({
      next: () => {
        this.conversations.update((list) => list.filter((c) => c.id !== id));
        if (this.currentConversationId() === id) {
          this.newChat();
        }
      },
    });
  }

  send(): void {
    const question = this.questionText().trim();
    if (!question || this.loading()) {
      return;
    }

    this.messages.update((msgs) => [
      ...msgs,
      { role: 'user', text: question },
      { role: 'assistant', text: '', pending: true },
    ]);
    this.questionText.set('');
    this.loading.set(true);
    this.scrollToBottom();

    this.chatService.ask({ question, conversationId: this.currentConversationId() }).subscribe({
      next: (res) => {
        this.loading.set(false);
        this.currentConversationId.set(res.conversationId);
        this.replaceLastAssistantMessage({ role: 'assistant', text: res.answer, sources: res.sources });
        this.scrollToBottom();
        this.refreshConversations();
      },
      error: (err: HttpErrorResponse) => {
        this.loading.set(false);
        const body = err.error as ErrorResponse | undefined;
        this.replaceLastAssistantMessage({
          role: 'assistant',
          text: body?.message ?? 'Doslo je do greske prilikom odgovaranja. Pokusajte ponovo.',
        });
        this.scrollToBottom();
      },
    });
  }

  private replaceLastAssistantMessage(message: ChatMessage): void {
    this.messages.update((msgs) => {
      const copy = [...msgs];
      copy[copy.length - 1] = message;
      return copy;
    });
  }

  private scrollToBottom(): void {
    queueMicrotask(() => {
      this.scrollAnchor?.nativeElement.scrollIntoView({ behavior: 'smooth' });
    });
  }

  bubbleClasses(message: ChatMessage): string {
    const base = 'max-w-[80%] rounded-xl px-4 py-2 text-sm';
    return message.role === 'user'
      ? `${base} bg-slate-900 text-white dark:bg-slate-100 dark:text-slate-900`
      : `${base} bg-slate-100 text-slate-900 dark:bg-slate-800 dark:text-slate-100`;
  }
}
