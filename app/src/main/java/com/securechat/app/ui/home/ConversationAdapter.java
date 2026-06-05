package com.securechat.app.ui.home;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.securechat.app.R;
import com.securechat.app.data.model.Conversation;
import com.securechat.app.utils.DateUtils;

/**
 * RecyclerView adapter for conversation list items.
 * Uses DiffUtil for efficient updates.
 */
public class ConversationAdapter extends ListAdapter<Conversation, ConversationAdapter.ViewHolder> {

    private OnConversationClickListener clickListener;

    public interface OnConversationClickListener {
        void onConversationClick(Conversation conversation);
    }

    public ConversationAdapter() {
        super(DIFF_CALLBACK);
    }

    public void setOnConversationClickListener(OnConversationClickListener listener) {
        this.clickListener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_conversation, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Conversation conversation = getItem(position);
        holder.bind(conversation);
    }

    class ViewHolder extends RecyclerView.ViewHolder {

        private final TextView avatarText;
        private final View onlineDot;
        private final TextView contactName;
        private final TextView timestamp;
        private final TextView lastMessage;
        private final TextView unreadBadge;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            avatarText = itemView.findViewById(R.id.avatarText);
            onlineDot = itemView.findViewById(R.id.onlineDot);
            contactName = itemView.findViewById(R.id.contactName);
            timestamp = itemView.findViewById(R.id.timestamp);
            lastMessage = itemView.findViewById(R.id.lastMessage);
            unreadBadge = itemView.findViewById(R.id.unreadBadge);
        }

        void bind(Conversation conversation) {
            // Avatar initial
            String name = conversation.getParticipantName();
            if (name != null && !name.isEmpty()) {
                avatarText.setText(String.valueOf(name.charAt(0)).toUpperCase());
            }

            // Online dot
            onlineDot.setVisibility(conversation.isParticipantOnline() ? View.VISIBLE : View.GONE);

            // Contact name
            contactName.setText(name);

            // Timestamp
            if (conversation.getLastMessageTime() > 0) {
                timestamp.setText(DateUtils.formatConversationTime(conversation.getLastMessageTime()));
            } else {
                timestamp.setText("");
            }

            // Last message preview — always encrypted placeholder
            lastMessage.setText(conversation.getLastMessagePreview());

            // Unread badge
            int unread = conversation.getUnreadCount();
            if (unread > 0) {
                unreadBadge.setVisibility(View.VISIBLE);
                unreadBadge.setText(unread > 99 ? "99+" : String.valueOf(unread));
            } else {
                unreadBadge.setVisibility(View.GONE);
            }

            // Click listener
            itemView.setOnClickListener(v -> {
                if (clickListener != null) {
                    clickListener.onConversationClick(conversation);
                }
            });
        }
    }

    private static final DiffUtil.ItemCallback<Conversation> DIFF_CALLBACK =
            new DiffUtil.ItemCallback<Conversation>() {
                @Override
                public boolean areItemsTheSame(@NonNull Conversation oldItem,
                                                @NonNull Conversation newItem) {
                    return oldItem.getId() != null && oldItem.getId().equals(newItem.getId());
                }

                @Override
                public boolean areContentsTheSame(@NonNull Conversation oldItem,
                                                   @NonNull Conversation newItem) {
                    return oldItem.getLastMessageTime() == newItem.getLastMessageTime()
                            && oldItem.getUnreadCount() == newItem.getUnreadCount()
                            && oldItem.isParticipantOnline() == newItem.isParticipantOnline();
                }
            };
}
