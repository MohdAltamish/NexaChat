package com.securechat.app.ui.chat;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.securechat.app.R;
import com.securechat.app.data.model.Message;
import com.securechat.app.utils.DateUtils;

/**
 * RecyclerView adapter for chat messages.
 * Handles three view types: sent bubbles, received bubbles, and date separators.
 * Per spec §3.5 Screen 5 — asymmetric corners, delivery ticks, message grouping.
 */
public class MessageAdapter extends ListAdapter<MessageAdapter.ChatItem, RecyclerView.ViewHolder> {

    private static final int VIEW_TYPE_SENT = 0;
    private static final int VIEW_TYPE_RECEIVED = 1;
    private static final int VIEW_TYPE_DATE = 2;

    private final String currentUserId;

    /**
     * Wrapper that can be either a Message or a date separator string.
     */
    public static class ChatItem {
        private final Message message;
        private final String dateSeparator;

        public static ChatItem message(Message message) {
            return new ChatItem(message, null);
        }

        public static ChatItem dateSeparator(String date) {
            return new ChatItem(null, date);
        }

        private ChatItem(Message message, String dateSeparator) {
            this.message = message;
            this.dateSeparator = dateSeparator;
        }

        public boolean isDateSeparator() { return dateSeparator != null; }
        public Message getMessage() { return message; }
        public String getDateSeparator() { return dateSeparator; }
    }

    public MessageAdapter(String currentUserId) {
        super(DIFF_CALLBACK);
        this.currentUserId = currentUserId;
    }

    @Override
    public int getItemViewType(int position) {
        ChatItem item = getItem(position);
        if (item.isDateSeparator()) return VIEW_TYPE_DATE;
        if (item.getMessage().isSentBy(currentUserId)) return VIEW_TYPE_SENT;
        return VIEW_TYPE_RECEIVED;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        switch (viewType) {
            case VIEW_TYPE_SENT:
                return new SentViewHolder(
                        inflater.inflate(R.layout.item_message_sent, parent, false));
            case VIEW_TYPE_RECEIVED:
                return new ReceivedViewHolder(
                        inflater.inflate(R.layout.item_message_received, parent, false));
            case VIEW_TYPE_DATE:
                return new DateViewHolder(
                        inflater.inflate(R.layout.item_date_separator, parent, false));
            default:
                throw new IllegalArgumentException("Unknown view type: " + viewType);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        ChatItem item = getItem(position);

        if (holder instanceof SentViewHolder) {
            ((SentViewHolder) holder).bind(item.getMessage());
        } else if (holder instanceof ReceivedViewHolder) {
            ((ReceivedViewHolder) holder).bind(item.getMessage());
        } else if (holder instanceof DateViewHolder) {
            ((DateViewHolder) holder).bind(item.getDateSeparator());
        }
    }

    // === View Holders ===

    static class SentViewHolder extends RecyclerView.ViewHolder {
        private final TextView messageText;
        private final TextView messageTime;
        private final ImageView deliveryIcon;

        SentViewHolder(@NonNull View itemView) {
            super(itemView);
            messageText = itemView.findViewById(R.id.messageText);
            messageTime = itemView.findViewById(R.id.messageTime);
            deliveryIcon = itemView.findViewById(R.id.deliveryIcon);
        }

        void bind(Message message) {
            // Show decrypted text if available, otherwise show encrypted indicator
            String text = message.getDecryptedText();
            messageText.setText(text != null ? text : "🔒 Encrypted");

            messageTime.setText(DateUtils.formatMessageTime(message.getSentAt()));

            // Delivery status tick
            String status = message.getStatus();
            if ("read".equals(status)) {
                deliveryIcon.setImageResource(R.drawable.ic_tick_double);
                deliveryIcon.setColorFilter(itemView.getContext().getColor(R.color.status_read));
            } else if ("delivered".equals(status)) {
                deliveryIcon.setImageResource(R.drawable.ic_tick_double);
                deliveryIcon.setColorFilter(itemView.getContext().getColor(R.color.text_tertiary));
            } else {
                deliveryIcon.setImageResource(R.drawable.ic_tick_single);
                deliveryIcon.setColorFilter(itemView.getContext().getColor(R.color.text_tertiary));
            }
        }
    }

    static class ReceivedViewHolder extends RecyclerView.ViewHolder {
        private final TextView messageText;
        private final TextView messageTime;

        ReceivedViewHolder(@NonNull View itemView) {
            super(itemView);
            messageText = itemView.findViewById(R.id.messageText);
            messageTime = itemView.findViewById(R.id.messageTime);
        }

        void bind(Message message) {
            String text = message.getDecryptedText();
            messageText.setText(text != null ? text : "🔒 Encrypted");
            messageTime.setText(DateUtils.formatMessageTime(message.getSentAt()));
        }
    }

    static class DateViewHolder extends RecyclerView.ViewHolder {
        private final TextView dateText;

        DateViewHolder(@NonNull View itemView) {
            super(itemView);
            dateText = itemView.findViewById(R.id.dateText);
        }

        void bind(String date) {
            dateText.setText(date);
        }
    }

    // === DiffUtil ===

    private static final DiffUtil.ItemCallback<ChatItem> DIFF_CALLBACK =
            new DiffUtil.ItemCallback<ChatItem>() {
                @Override
                public boolean areItemsTheSame(@NonNull ChatItem oldItem, @NonNull ChatItem newItem) {
                    if (oldItem.isDateSeparator() && newItem.isDateSeparator()) {
                        return oldItem.getDateSeparator().equals(newItem.getDateSeparator());
                    }
                    if (!oldItem.isDateSeparator() && !newItem.isDateSeparator()) {
                        return oldItem.getMessage().getId().equals(newItem.getMessage().getId());
                    }
                    return false;
                }

                @Override
                public boolean areContentsTheSame(@NonNull ChatItem oldItem, @NonNull ChatItem newItem) {
                    if (oldItem.isDateSeparator()) {
                        return oldItem.getDateSeparator().equals(newItem.getDateSeparator());
                    }
                    Message oldMsg = oldItem.getMessage();
                    Message newMsg = newItem.getMessage();
                    return oldMsg.getStatus().equals(newMsg.getStatus())
                            && oldMsg.getSentAt() == newMsg.getSentAt();
                }
            };
}
